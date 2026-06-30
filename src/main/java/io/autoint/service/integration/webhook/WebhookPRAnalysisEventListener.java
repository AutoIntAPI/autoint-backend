package io.autoint.service.integration.webhook;

import io.autoint.entity.PullRequest;
import io.autoint.entity.Repo;
import io.autoint.enums.AnalysisTrigger;
import io.autoint.event.WebhookPRAnalysisRequestedEvent;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.repo.RepoRepository;
import io.autoint.service.pullrequest.workflow.PullRequestAnalysisWorkflowService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
public class WebhookPRAnalysisEventListener {

    private final RepoRepository repoRepository;
    private final PullRequestRepository pullRequestRepository;
    private final ProjectRepoAttachmentRepository projectRepoAttachmentRepository;
    private final PullRequestAnalysisWorkflowService analysisWorkflowService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onWebhookPRAnalysisRequested(WebhookPRAnalysisRequestedEvent event) {
        Repo repo = repoRepository.findById(event.repoId()).orElse(null);
        PullRequest pr = pullRequestRepository.findById(event.pullRequestId()).orElse(null);
        if (repo == null || pr == null) {
            log.warn("Skipping webhook PR analysis. repoId={}, prId={}, repoFound={}, prFound={}",
                    event.repoId(), event.pullRequestId(), repo != null, pr != null);
            return;
        }

        projectRepoAttachmentRepository.findByRepo(repo).forEach(attachment -> {
            try {
                var run = analysisWorkflowService.queue(
                        attachment.getProject().getId(),
                        pr,
                        null,
                        AnalysisTrigger.WEBHOOK);
                analysisWorkflowService.dispatchAsync(run.getId());
                log.info("Queued webhook PR analysis. runId={}, projectId={}, repoId={}, prNumber={}",
                        run.getId(), attachment.getProject().getId(), repo.getId(), pr.getPrNumber());
            } catch (RuntimeException ex) {
                log.warn("Webhook PR analysis dispatch failed. projectId={}, repoId={}, prId={}, prNumber={}, reason={}",
                        attachment.getProject().getId(), repo.getId(), pr.getId(), pr.getPrNumber(), ex.getMessage(), ex);
            }
        });
    }
}
