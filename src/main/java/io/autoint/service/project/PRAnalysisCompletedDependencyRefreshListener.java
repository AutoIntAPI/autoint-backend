package io.autoint.service.project;

import java.util.UUID;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.autoint.event.PRAnalysisCompletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class PRAnalysisCompletedDependencyRefreshListener {
    private final ProjectDependencyAnalysisRunService projectDependencyAnalysisRunService;
    private final DependencyAnalysisDispatchService dependencyAnalysisDispatchService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handlePRAnalysisCompleted(PRAnalysisCompletedEvent event) {
        try {
            log.info("PR analysis completed event received. analysisRunId={}, prId={}, projectId={}",
                    event.analysisRunId(), event.pullRequestId(), event.projectId());

                //trigger dependency analysis fix 
            
        } catch (RuntimeException ex) {
            log.error("Error handling PR analysis completed event. analysisRunId={}, prId={}, projectId={}",
                    event.analysisRunId(), event.pullRequestId(), event.projectId(), ex);
        }
    }
}
