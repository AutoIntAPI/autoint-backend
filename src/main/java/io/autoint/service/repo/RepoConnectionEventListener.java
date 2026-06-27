package io.autoint.service.repo;

import java.util.List;
import java.util.Map;

import org.springframework.context.event.EventListener;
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

    @EventListener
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
        syncOpenPullRequests(repo);
    }

    private void installGitHubWebhook(Repo repo) {
        log.info("Reconciling GitHub webhook for repo: {}", repo.getFullName());
        try {
            String accessToken = gitHubApiClient.resolveToken(repo);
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

    private void syncOpenPullRequests(Repo repo) {
        log.info("Starting initial PR sync for repo {}", repo.getFullName());
        try {
            List<Map<String, Object>> prs = gitHubApiClient.listPullRequests(
                    repo.getFullName(),
                    gitHubApiClient.resolveToken(repo));

            log.info("Found {} open PR(s) for repo {}", prs == null ? 0 : prs.size(), repo.getFullName());

            for (Map<String, Object> pr : prs) {
                int prNumber = (Integer) pr.get("number");
                if (pullRequestRepository.existsByRepoIdAndPrNumber(repo.getId(), prNumber)) {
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
            }
            log.info("Completed initial PR sync for repo {}", repo.getFullName());
        } catch (Exception ex) {
            log.warn("Initial PR sync failed for repo {}: {}", repo.getFullName(), ex.getMessage());
        }
    }
}
