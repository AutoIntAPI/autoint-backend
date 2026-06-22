package io.autoint.service.repo;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.autoint.entity.PullRequest;
import io.autoint.entity.Repo;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import io.autoint.enums.RepoProvider;
import io.autoint.enums.WebhookStatus;
import io.autoint.event.RepoInstalledEvent;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.repo.RepoRepository;
import io.autoint.service.integration.GitHubApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class RepoConnectionEventListener {

    private final RepoRepository repoRepository;
    private final PullRequestRepository pullRequestRepository;
    private final GitHubApiClient gitHubApiClient;

    @org.springframework.transaction.event.TransactionalEventListener(phase = org.springframework.transaction.event.TransactionPhase.AFTER_COMMIT)
    public void onRepoInstalled(RepoInstalledEvent event) {
        
        Repo repo = repoRepository.findById(event.getRepoId()).orElse(null);

        log.info("[RepoConnectionEventListener] Processing installation for repo {}", repo.getFullName());

        if (repo.getProvider() != RepoProvider.GITHUB) {
            log.info("[RepoConnectionEventListener] provider {} is not supported yet for repo {}",
                    repo.getProvider(), repo.getId());
            return;
        }

        installGitHubWebhook(repo);
        syncOpenPullRequests(repo);
        
        log.info("[RepoConnectionEventListener] Finished processing installation for repo {}", repo.getFullName());
    }

    private void installGitHubWebhook(Repo repo) {
        log.info("[Webhook] Installing GitHub webhook for repo: {} -> {}", repo.getFullName(), repo.getWebhookUrl());
        try {
            gitHubApiClient.installWebhook(
                    repo.getFullName(),
                    gitHubApiClient.resolveToken(repo),
                    repo.getWebhookUrl(),
                    repo.getWebhookSecret());
            repo.setWebhookStatus(WebhookStatus.ACTIVE);
            repoRepository.save(repo);
            log.info("[Webhook] Successfully installed GitHub webhook for repo: {}", repo.getFullName());
        } catch (Exception ex) {
            repo.setWebhookStatus(WebhookStatus.FAILED);
            repoRepository.save(repo);
            log.error("[Webhook] GitHub webhook installation failed for repo: {} - {}",
                    repo.getFullName(), ex.getMessage(), ex);
        }
    }

    private void syncOpenPullRequests(Repo repo) {
        try {
            List<Map<String, Object>> prs = gitHubApiClient.listOpenPullRequests(
                    repo.getFullName(),
                    gitHubApiClient.resolveToken(repo));

            for (Map<String, Object> pr : prs) {
                int prNumber = (Integer) pr.get("number");
                if (pullRequestRepository.existsByRepoIdAndPrNumber(repo.getId(), prNumber)) {
                    log.info("[RepoConnectionEventListener] PR #{} already exists for repo {}, skipping",
                            prNumber, repo.getFullName());
                    continue;
                }

                String title = (String) pr.get("title");
                Map<String, Object> user = (Map<String, Object>) pr.get("user");
                String author = user != null ? (String) user.get("login") : "unknown";
                Map<String, Object> head = (Map<String, Object>) pr.get("head");
                Map<String, Object> base = (Map<String, Object>) pr.get("base");
                String sourceBranch = head != null ? (String) head.get("ref") : "";
                String targetBranch = base != null ? (String) base.get("ref") : "";

                pullRequestRepository.save(PullRequest.builder()
                        .repo(repo)
                        .prNumber(prNumber)
                        .title(title != null ? title : "")
                        .author(author)
                        .sourceBranch(sourceBranch != null ? sourceBranch : "")
                        .targetBranch(targetBranch != null ? targetBranch : "")
                        .status(PRStatus.OPEN)
                        .analysisStatus(AnalysisStatus.PENDING)
                        .build());
                log.info("[RepoConnectionEventListener] Synced open PR #{} for repo {}", prNumber, repo.getFullName());
            }
        } catch (Exception ex) {
            log.warn("[RepoConnectionEventListener] Initial PR sync failed for repo {}: {}", repo.getFullName(), ex.getMessage());
        }
    }
}
