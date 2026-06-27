package io.autoint.service.project;

import org.springframework.context.event.EventListener;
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
    
    @EventListener
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleProjectReposUpdatedEvent(ProjectReposUpdatedEvent event) {
        
        log.info("Project Repos Updated Event received for projectId: " + event.projectId() + ", userId: " + event.userId());
        ProjectDependencyAnalysisRun projectDependencyAnalysisRun = projectDependencyAnalysisRunService.create(event.projectId());
        log.info("ProjectDependencyAnalysisRun created for projectId: " + projectDependencyAnalysisRun.getProject().getId() + ", analysisRunId: " + projectDependencyAnalysisRun.getAnalysisRunId());
    }
}
