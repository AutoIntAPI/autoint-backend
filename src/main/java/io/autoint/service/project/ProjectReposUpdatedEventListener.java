package io.autoint.service.project;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.event.ProjectReposUpdatedEvent;
import io.autoint.service.project.ProjectDependencyAnalysisRunService.DependencyAnalysisRunCreation;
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

        DependencyAnalysisRunCreation creation = projectDependencyAnalysisRunService
                .createQueuedRunForDispatch(event.projectId(), event.userId());
        ProjectDependencyAnalysisRun run = creation.run();

        log.info("Project dependency analysis run ready. projectId={}, analysisRunId={}, repoCount={}, created={}",
                run.getProject().getId(), run.getAnalysisRunId(), run.getRepoCount(), creation.created());
        if (creation.created() && run.getRepoCount() > 0) {
            dependencyAnalysisDispatchService.dispatchAsync(run.getAnalysisRunId());
        }
    }
}
