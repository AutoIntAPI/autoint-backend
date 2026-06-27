package io.autoint.service.integration;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.entity.PullRequest;
import io.autoint.entity.Repo;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import io.autoint.enums.RepoProvider;
import io.autoint.event.WebhookReceivedEvent;
import io.autoint.exception.NotFoundException;
import io.autoint.exception.UnauthorizedException;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.repo.RepoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class WebhookService {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final RepoRepository repoRepository;
    private final PullRequestRepository pullRequestRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public void handleGitHubWebhook(String eventType, String signatureHeader, String rawBody) {
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("X-GitHub-Event header is missing.");
        }

        String fullName = extractGitHubFullName(rawBody);
        if ("ping".equals(eventType)) {
            log.info("GitHub webhook ping received. repoFullName={}", fullName);
            return;
        }

        // Resolve repo from payload before signature check requires knowing the repo
        // secret.
        // Strategy: extract fullName from payload, look up repo, then validate
        // signature.
        Repo repo = repoRepository.findByProviderAndFullName(RepoProvider.GITHUB, fullName)
                .orElseThrow(() -> new NotFoundException(
                        "No connected GitHub repository found for: " + fullName));

        if (!validateGitHubSignature(rawBody, signatureHeader, repo.getWebhookSecret())) {
            throw new UnauthorizedException("Invalid GitHub webhook signature.");
        }

        if (!"pull_request".equals(eventType)) {
            log.warn("Unhandled GitHub event type: {}", eventType);
            return;
        }

        String action = extractJsonStringField(rawBody, "action");
        Integer prNumber = extractJsonIntField(rawBody, "number");
        String prTitle = extractNestedJsonStringField(rawBody, "pull_request", "title");
        String author = extractNestedNestedStringField(rawBody, "pull_request", "user", "login");
        String sourceBranch = extractNestedNestedStringField(rawBody, "pull_request", "head", "ref");
        String targetBranch = extractNestedNestedStringField(rawBody, "pull_request", "base", "ref");

        if (prNumber == null || prTitle == null) {
            log.warn("GitHub PR event missing required fields — skipping.");
            return;
        }

        PRStatus prStatus = switch (action != null ? action : "") {
            case "closed" -> {
                boolean merged = extractNestedJsonBooleanField(rawBody, "pull_request", "merged");
                yield merged ? PRStatus.MERGED : PRStatus.CLOSED;
            }
            default -> PRStatus.OPEN;
        };

        upsertPullRequest(repo, prNumber, prTitle, author, sourceBranch, targetBranch, prStatus);

        // ⚠️ REVIEW LATER: queue_pr_analysis async side effect not yet implemented
        eventPublisher.publishEvent(new WebhookReceivedEvent(RepoProvider.GITHUB, eventType, repo.getId(), prNumber));
    }

    @Transactional
    public void handleGitLabWebhook(String eventType, String tokenHeader, String rawBody) {
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("X-Gitlab-Event header is missing.");
        }

        String fullName = extractGitLabFullName(rawBody);
        Repo repo = repoRepository.findByProviderAndFullName(RepoProvider.GITLAB, fullName)
                .orElseThrow(() -> new NotFoundException(
                        "No connected GitLab repository found for: " + fullName));

        if (!validateGitLabToken(tokenHeader, repo.getWebhookSecret())) {
            throw new UnauthorizedException("Invalid GitLab webhook token.");
        }

        if (!"Merge Request Hook".equals(eventType)) {
            log.warn("Unhandled GitLab event type: {}", eventType);
            return;
        }

        String action = extractNestedJsonStringField(rawBody, "object_attributes", "action");
        Integer prNumber = extractNestedJsonIntField(rawBody, "object_attributes", "iid");
        String prTitle = extractNestedJsonStringField(rawBody, "object_attributes", "title");
        String author = extractNestedNestedStringField(rawBody, "user", "username", null);
        String sourceBranch = extractNestedJsonStringField(rawBody, "object_attributes", "source_branch");
        String targetBranch = extractNestedJsonStringField(rawBody, "object_attributes", "target_branch");

        if (prNumber == null || prTitle == null) {
            log.warn("GitLab MR event missing required fields — skipping.");
            return;
        }

        PRStatus prStatus = switch (action != null ? action : "") {
            case "close" -> PRStatus.CLOSED;
            case "merge" -> PRStatus.MERGED;
            default -> PRStatus.OPEN;
        };

        upsertPullRequest(repo, prNumber, prTitle,
                author != null ? author : "unknown",
                sourceBranch != null ? sourceBranch : "",
                targetBranch != null ? targetBranch : "",
                prStatus);

        // ⚠️ REVIEW LATER: queue_pr_analysis async side effect not yet implemented
        eventPublisher.publishEvent(new WebhookReceivedEvent(RepoProvider.GITLAB, eventType, repo.getId(), prNumber));
    }

    public boolean validateGitHubSignature(String payload, String signatureHeader, String secret) {
        if (signatureHeader == null || !signatureHeader.startsWith("sha256=")) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            byte[] computedHash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String computedHex = "sha256=" + HexFormat.of().formatHex(computedHash);
            // Constant-time comparison to prevent timing attacks
            return MessageDigest.isEqual(
                    computedHex.getBytes(StandardCharsets.UTF_8),
                    signatureHeader.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            log.error("HMAC-SHA256 computation failed", e);
            return false;
        }
    }

    public boolean validateGitLabToken(String tokenHeader, String secret) {
        if (tokenHeader == null || secret == null) {
            return false;
        }
        return tokenHeader.equals(secret);
    }

    // ── private helpers ───────────────────────────────────────────────────────

    private void upsertPullRequest(Repo repo, int prNumber, String title,
            String author, String sourceBranch, String targetBranch,
            PRStatus status) {
        PullRequest pr = pullRequestRepository
                .findByRepoId(repo.getId()).stream()
                .filter(p -> p.getPrNumber() == prNumber)
                .findFirst()
                .orElseGet(() -> PullRequest.builder()
                        .repo(repo)
                        .prNumber(prNumber)
                        .analysisStatus(AnalysisStatus.PENDING)
                        .build());

        pr.setTitle(title);
        pr.setAuthor(author != null ? author : "unknown");
        pr.setSourceBranch(sourceBranch != null ? sourceBranch : "");
        pr.setTargetBranch(targetBranch != null ? targetBranch : "");
        pr.setStatus(status);
        pullRequestRepository.save(pr);
    }

    // ── minimal JSON field extractors (no Jackson dependency on raw body) ──────
    // ⚠️ REVIEW LATER: replace with proper Jackson ObjectNode parsing once webhook
    // parsing is productionised

    private String extractGitHubFullName(String body) {
        // "repository": { "full_name": "owner/repo" }
        String val = extractNestedJsonStringField(body, "repository", "full_name");
        return val != null ? val.toLowerCase() : "";
    }

    private String extractGitLabFullName(String body) {
        // "project": { "path_with_namespace": "owner/repo" }
        String val = extractNestedJsonStringField(body, "project", "path_with_namespace");
        return val != null ? val.toLowerCase() : "";
    }

    private String extractJsonStringField(String json, String field) {
        String key = "\"" + field + "\"";
        int idx = json.indexOf(key);
        if (idx < 0)
            return null;
        int colon = json.indexOf(':', idx + key.length());
        if (colon < 0)
            return null;
        int quote1 = json.indexOf('"', colon + 1);
        if (quote1 < 0)
            return null;
        int quote2 = json.indexOf('"', quote1 + 1);
        if (quote2 < 0)
            return null;
        return json.substring(quote1 + 1, quote2);
    }

    private Integer extractJsonIntField(String json, String field) {
        String key = "\"" + field + "\"";
        int idx = json.indexOf(key);
        if (idx < 0)
            return null;
        int colon = json.indexOf(':', idx + key.length());
        if (colon < 0)
            return null;
        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start)))
            start++;
        int end = start;
        while (end < json.length() && (Character.isDigit(json.charAt(end)) || json.charAt(end) == '-'))
            end++;
        if (start == end)
            return null;
        try {
            return Integer.parseInt(json.substring(start, end));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean extractJsonBooleanField(String json, String field) {
        String key = "\"" + field + "\"";
        int idx = json.indexOf(key);
        if (idx < 0)
            return false;
        int colon = json.indexOf(':', idx + key.length());
        if (colon < 0)
            return false;
        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start)))
            start++;
        return json.startsWith("true", start);
    }

    private boolean extractNestedJsonBooleanField(String json, String parent, String field) {
        String parentKey = "\"" + parent + "\"";
        int parentIdx = json.indexOf(parentKey);
        if (parentIdx < 0)
            return false;
        int brace = json.indexOf('{', parentIdx);
        if (brace < 0)
            return false;
        int end = findClosingBrace(json, brace);
        if (end < 0)
            return false;
        return extractJsonBooleanField(json.substring(brace, end + 1), field);
    }

    private String extractNestedJsonStringField(String json, String parent, String field) {
        String parentKey = "\"" + parent + "\"";
        int parentIdx = json.indexOf(parentKey);
        if (parentIdx < 0)
            return null;
        int brace = json.indexOf('{', parentIdx);
        if (brace < 0)
            return null;
        int end = findClosingBrace(json, brace);
        if (end < 0)
            return null;
        return extractJsonStringField(json.substring(brace, end + 1), field);
    }

    private Integer extractNestedJsonIntField(String json, String parent, String field) {
        String parentKey = "\"" + parent + "\"";
        int parentIdx = json.indexOf(parentKey);
        if (parentIdx < 0)
            return null;
        int brace = json.indexOf('{', parentIdx);
        if (brace < 0)
            return null;
        int end = findClosingBrace(json, brace);
        if (end < 0)
            return null;
        return extractJsonIntField(json.substring(brace, end + 1), field);
    }

    private String extractNestedNestedStringField(String json, String parent, String child, String field) {
        // For GitLab: "user": { "username": "..." } — field is null when child IS the
        // value
        if (field == null) {
            return extractNestedJsonStringField(json, parent, child);
        }
        String parentKey = "\"" + parent + "\"";
        int parentIdx = json.indexOf(parentKey);
        if (parentIdx < 0)
            return null;
        int brace = json.indexOf('{', parentIdx);
        if (brace < 0)
            return null;
        int end = findClosingBrace(json, brace);
        if (end < 0)
            return null;
        return extractNestedJsonStringField(json.substring(brace, end + 1), child, field);
    }

    private int findClosingBrace(String json, int openPos) {
        int depth = 0;
        for (int i = openPos; i < json.length(); i++) {
            if (json.charAt(i) == '{')
                depth++;
            else if (json.charAt(i) == '}') {
                depth--;
                if (depth == 0)
                    return i;
            }
        }
        return -1;
    }
}
