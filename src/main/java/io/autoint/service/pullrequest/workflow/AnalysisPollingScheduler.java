package io.autoint.service.pullrequest.workflow;

import io.autoint.config.GatewayProperties;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.enums.AnalysisStatus;
import io.autoint.repository.pullrequest.PullRequestAnalysisRunRepository;
import io.autoint.service.gateway.GatewayDiffAnalysisClient;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class AnalysisPollingScheduler {
    private final GatewayProperties properties;
    private final PullRequestAnalysisRunRepository runRepository;
    private final GatewayDiffAnalysisClient gatewayClient;
    private final AnalysisResultService resultService;
    private final AnalysisRunPersistenceService persistenceService;

    @Scheduled(fixedDelay = 60_000)
    public void pollOverdueRuns() {
        if (!properties.isManualWorkflowsEnabled()) return;
        for (PullRequestAnalysisRun run : runRepository.findByStatusAndNextPollAtLessThanEqual(
                AnalysisStatus.IN_PROGRESS, Instant.now())) poll(run);
    }

    private void poll(PullRequestAnalysisRun run) {
        if (run.getStartedAt() != null && run.getStartedAt().plusSeconds(1800).isBefore(Instant.now())) {
            persistenceService.markFailed(run.getId(), "ANALYSIS_TIMEOUT", "Analysis did not complete within 30 minutes.");
            log.info("Analysis timed out while polling. runId={}, taskId={}", run.getId(), run.getGatewayTaskId());
            return;
        }
        try {
            GatewayDiffAnalysisClient.AnalysisTaskResponse response = gatewayClient.getTask(run.getGatewayTaskId());
            if (response != null && ("COMPLETED".equalsIgnoreCase(response.status())
                    || "FAILED".equalsIgnoreCase(response.status()))) {
                log.info("Polling received terminal analysis result. runId={}, taskId={}, status={}",
                        run.getId(), response.taskId(), response.status());
                resultService.apply(run.getId(), response.taskId(), response.status(), response.report(), response.error());
            } else {
                scheduleNextPoll(run.getId());
            }
        } catch (RuntimeException ex) {
            log.warn("Analysis poll failed for run {}: {}", run.getId(), ex.getMessage());
            scheduleNextPoll(run.getId());
        }
    }

    void scheduleNextPoll(java.util.UUID runId) {
        runRepository.findById(runId).ifPresent(run -> {
            run.setNextPollAt(Instant.now().plusSeconds(60));
            runRepository.save(run);
        });
    }
}
