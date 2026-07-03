package io.autoint.service.repo;

import java.util.List;
import java.util.Map;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.autoint.entity.PullRequest;
import io.autoint.entity.Repo;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import io.autoint.enums.RepoProvider;
import io.autoint.enums.WebhookStatus;
import io.autoint.event.RepoInstalledEvent;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.repo.RepoRepository;
import io.autoint.service.integration.client.GitHubApiClient;
import io.autoint.service.pullrequest.workflow.GitHubRepoTokenResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class RepoConnectionEventListener {

    private final RepoRepository repoRepository;
    private final PullRequestRepository pullRequestRepository;
    private final GitHubApiClient gitHubApiClient;
    private final GitHubRepoTokenResolver tokenResolver;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRepoInstalled(RepoInstalledEvent event) {
        Repo repo = repoRepository.findById(event.getRepoId()).orElse(null);
        if (repo == null) {
            log.warn("RepoConnectionEventListener: repo {} not found, skipping installation setup", event.getRepoId());
            return;
        }

        if (repo.getProvider() != RepoProvider.GITHUB) {
            log.info("RepoConnectionEventListener: provider {} is not supported yet for repo {}",
                    repo.getProvider(), repo.getId());
            return;
        }

        installGitHubWebhook(repo);
        syncPullRequests(repo);
    }

    private void installGitHubWebhook(Repo repo) {
        log.info("Reconciling GitHub webhook for repo: {}", repo.getFullName());
        try {
            String accessToken = tokenResolver.resolveAccessToken(repo);
            if (repo.getGithubInstallation() == null && (accessToken == null || accessToken.isBlank())) {
                repo.setWebhookStatus(WebhookStatus.PENDING);
                repoRepository.save(repo);
                log.info("Skipping webhook installation for public repo {} because no access token is stored",
                        repo.getFullName());
                return;
            }
            GitHubApiClient.RepoWebhook existingWebhook = gitHubApiClient.findWebhookByUrl(
                    repo.getFullName(),
                    accessToken,
                    repo.getWebhookUrl());

            if (existingWebhook != null) {
                log.info("Updating existing GitHub webhook for repo: {}", repo.getFullName());
                gitHubApiClient.updateWebhook(
                        repo.getFullName(),
                        accessToken,
                        existingWebhook.id(),
                        repo.getWebhookUrl(),
                        repo.getWebhookSecret());
                log.info("Successfully updated GitHub webhook for repo: {}", repo.getFullName());
            } else {
                log.info("Installing GitHub webhook for repo: {}", repo.getFullName());
                gitHubApiClient.installWebhook(
                        repo.getFullName(),
                        accessToken,
                        repo.getWebhookUrl(),
                        repo.getWebhookSecret());
                log.info("Successfully installed GitHub webhook for repo: {}", repo.getFullName());
            }

            repo.setWebhookStatus(WebhookStatus.ACTIVE);
            repoRepository.save(repo);
        } catch (Exception ex) {
            repo.setWebhookStatus(WebhookStatus.FAILED);
            repoRepository.save(repo);
            log.error("GitHub webhook reconciliation failed for repo: {} - {}",
                    repo.getFullName(), ex.getMessage(), ex);
        }
    }

    private void syncPullRequests(Repo repo) {
        log.info("Starting initial PR sync for repo {}", repo.getFullName());
        try {
            List<Map<String, Object>> prs = gitHubApiClient.listPullRequests(
                    repo.getFullName(),
                    tokenResolver.resolveAccessToken(repo));

            log.info("Found {} pull request(s) for repo {}", prs == null ? 0 : prs.size(), repo.getFullName());

            for (Map<String, Object> pr : prs) {
                int prNumber = (Integer) pr.get("number");
                PullRequest entity = pullRequestRepository.findByRepoId(repo.getId()).stream()
                        .filter(existing -> existing.getPrNumber() == prNumber)
                        .findFirst()
                        .orElseGet(() -> PullRequest.builder()
                                .repo(repo)
                                .prNumber(prNumber)
                                .analysisStatus(AnalysisStatus.PENDING)
                                .build());

                String title = (String) pr.get("title");
                Map<String, Object> user = (Map<String, Object>) pr.get("user");
                String author = user != null ? (String) user.get("login") : "unknown";
                Map<String, Object> head = (Map<String, Object>) pr.get("head");
                Map<String, Object> base = (Map<String, Object>) pr.get("base");
                String sourceBranch = head != null ? (String) head.get("ref") : "";
                String targetBranch = base != null ? (String) base.get("ref") : "";

                entity.setTitle(title != null ? title : "");
                entity.setAuthor(author);
                entity.setSourceBranch(sourceBranch != null ? sourceBranch : "");
                entity.setTargetBranch(targetBranch != null ? targetBranch : "");
                entity.setStatus(resolveGitHubPrStatus(pr));
                pullRequestRepository.save(entity);
            }
            log.info("Completed initial PR sync for repo {}", repo.getFullName());
        } catch (Exception ex) {
            log.warn("Initial PR sync failed for repo {}: {}", repo.getFullName(), ex.getMessage());
        }
    }

    private PRStatus resolveGitHubPrStatus(Map<String, Object> pr) {
        String state = (String) pr.get("state");
        if ("closed".equalsIgnoreCase(state)) {
            return pr.get("merged_at") != null ? PRStatus.MERGED : PRStatus.CLOSED;
        }
        return PRStatus.OPEN;
    }
}
