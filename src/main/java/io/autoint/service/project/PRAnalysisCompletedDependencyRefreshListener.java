package io.autoint.service.project;

import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.event.PRAnalysisCompletedEvent;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
@Slf4j
@RequiredArgsConstructor
public class PRAnalysisCompletedDependencyRefreshListener {
    private final ProjectDependencyAnalysisRunService projectDependencyAnalysisRunService;
    private final DependencyAnalysisDispatchService dependencyAnalysisDispatchService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handlePRAnalysisCompleted(PRAnalysisCompletedEvent event) {
        UUID dependencyAnalysisRunId = null;
        try {
            log.info("PR analysis completed event received. analysisRunId={}, prId={}, projectId={}",
                    event.analysisRunId(), event.pullRequestId(), event.projectId());
            ProjectDependencyAnalysisRun dependencyRun =
                    projectDependencyAnalysisRunService.createSystemQueuedRun(event.projectId());
            dependencyAnalysisRunId = dependencyRun.getAnalysisRunId();
            log.info("Project dependency refresh queued after PR analysis. analysisRunId={}, dependencyAnalysisRunId={}, projectId={}, repoCount={}",
                    event.analysisRunId(), dependencyAnalysisRunId, event.projectId(), dependencyRun.getRepoCount());
            if (dependencyRun.getRepoCount() > 0) {
                dependencyAnalysisDispatchService.dispatchAsync(dependencyAnalysisRunId);
            }
        } catch (RuntimeException ex) {
            log.warn("Failed to queue dependency refresh after PR analysis. analysisRunId={}, prId={}, projectId={}, reason={}",
                    event.analysisRunId(), event.pullRequestId(), event.projectId(), ex.getMessage(), ex);
            if (dependencyAnalysisRunId != null) {
                try {
                    projectDependencyAnalysisRunService.markDispatchFailed(dependencyAnalysisRunId, ex);
                } catch (RuntimeException markEx) {
                    log.warn("Failed to mark dependency refresh dispatch failure. dependencyAnalysisRunId={}, reason={}",
                            dependencyAnalysisRunId, markEx.getMessage(), markEx);
                }
            }
        }
    }
}
