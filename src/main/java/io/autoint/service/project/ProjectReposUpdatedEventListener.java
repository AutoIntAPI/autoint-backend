package io.autoint.service.project;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.event.ProjectReposUpdatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class ProjectReposUpdatedEventListener {
    private final ProjectDependencyAnalysisRunService projectDependencyAnalysisRunService;
    private final DependencyAnalysisDispatchService dependencyAnalysisDispatchService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleProjectReposUpdatedEvent(ProjectReposUpdatedEvent event) {
        log.info("Project repos updated event received. projectId={}, userId={}",
                event.projectId(), event.userId());
        ProjectDependencyAnalysisRun projectDependencyAnalysisRun =
                projectDependencyAnalysisRunService.createSystemQueuedRun(event.projectId());
        log.info("Project dependency analysis run created. projectId={}, analysisRunId={}",
                projectDependencyAnalysisRun.getProject().getId(),
                projectDependencyAnalysisRun.getAnalysisRunId());
        if (projectDependencyAnalysisRun.getRepoCount() > 0) {
            dependencyAnalysisDispatchService.dispatchAsync(projectDependencyAnalysisRun.getAnalysisRunId());
        }
    }
}
