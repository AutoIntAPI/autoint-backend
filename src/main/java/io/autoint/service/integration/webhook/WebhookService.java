package io.autoint.service.integration.webhook;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.autoint.dto.pullrequest.AnalysisRunResponse;
import io.autoint.entity.PullRequest;
import io.autoint.entity.Repo;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.AnalysisTrigger;
import io.autoint.enums.PRStatus;
import io.autoint.enums.RepoProvider;
import io.autoint.event.WebhookReceivedEvent;
import io.autoint.exception.NotFoundException;
import io.autoint.exception.UnauthorizedException;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.repo.RepoRepository;
import io.autoint.service.pullrequest.workflow.PullRequestAnalysisWorkflowService;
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
    private final ObjectMapper objectMapper;
    private final PullRequestAnalysisWorkflowService analysisWorkflowService;
    private final ProjectRepoAttachmentRepository projectRepoAttachmentRepository;

    
    @Transactional
    public void handleGitHubWebhook(String eventType, String signatureHeader, String rawBody) {
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("X-GitHub-Event header is missing.");
        }

        JsonNode root = parsePayload(rawBody);
        String fullName = normalizeRepoFullName(getText(root.path("repository").path("full_name")));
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

        String action = getText(root.path("action"));
        Integer prNumber = getInt(root.path("number"));
        JsonNode pullRequestNode = root.path("pull_request");
        String prTitle = getText(pullRequestNode.path("title"));
        String author = getText(pullRequestNode.path("user").path("login"));
        String sourceBranch = getText(pullRequestNode.path("head").path("ref"));
        String targetBranch = getText(pullRequestNode.path("base").path("ref"));

        if (prNumber == null || prTitle == null) {
            log.warn("GitHub PR event missing required fields — skipping.");
            return;
        }

        PRStatus prStatus = switch (action != null ? action : "") {
            case "closed" -> {
                boolean merged = pullRequestNode.path("merged").asBoolean(false);
                yield merged ? PRStatus.MERGED : PRStatus.CLOSED;
            }
            default -> PRStatus.OPEN;
        };

        PullRequest pr = upsertPullRequest(repo, prNumber, prTitle, author, sourceBranch, targetBranch, prStatus);
        projectRepoAttachmentRepository.findByRepo(repo).forEach(attachment -> {
            AnalysisRunResponse run = analysisWorkflowService.start(
                    attachment.getProject().getId(),
                    pr,
                    null,
                    AnalysisTrigger.WEBHOOK);
            log.info("Queued webhook PR analysis. runId={}, projectId={}, repoId={}, prNumber={}",
                    run.getId(), attachment.getProject().getId(), repo.getId(), prNumber);
        });
       
        // TODO rename to pullRequestReceivedEvent and include PR number in event payload
        eventPublisher.publishEvent(new WebhookReceivedEvent(RepoProvider.GITHUB, eventType, repo.getId(), prNumber));
    }

    @Transactional
    public void handleGitLabWebhook(String eventType, String tokenHeader, String rawBody) {
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("X-Gitlab-Event header is missing.");
        }

        JsonNode root = parsePayload(rawBody);
        String fullName = normalizeRepoFullName(getText(root.path("project").path("path_with_namespace")));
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

        JsonNode objectAttributes = root.path("object_attributes");
        String action = getText(objectAttributes.path("action"));
        Integer prNumber = getInt(objectAttributes.path("iid"));
        String prTitle = getText(objectAttributes.path("title"));
        String author = getText(root.path("user").path("username"));
        String sourceBranch = getText(objectAttributes.path("source_branch"));
        String targetBranch = getText(objectAttributes.path("target_branch"));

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
        return MessageDigest.isEqual(
                tokenHeader.getBytes(StandardCharsets.UTF_8),
                secret.getBytes(StandardCharsets.UTF_8));
    }

    // ── private helpers ───────────────────────────────────────────────────────

    private PullRequest upsertPullRequest(Repo repo, int prNumber, String title,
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
        return pr;
    }

    private JsonNode parsePayload(String rawBody) {
        try {
            return objectMapper.readTree(rawBody);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Webhook payload must be valid JSON.", ex);
        }
    }

    private String getText(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String value = node.asText();
        return value == null || value.isBlank() ? null : value;
    }

    private Integer getInt(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull() || !node.canConvertToInt()) {
            return null;
        }
        return node.intValue();
    }

    private String normalizeRepoFullName(String value) {
        return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
    }
}
