package io.autoint.service.pullrequest.workflow;

import io.autoint.dto.pullrequest.FixCallbackRequest;
import io.autoint.dto.pullrequest.FixRunResponse;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.entity.PullRequestFixRun;
import io.autoint.enums.FixRunStatus;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.pullrequest.PullRequestFixRunRepository;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FixRunPersistenceService {
    private final PullRequestFixRunRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PullRequestFixRun save(PullRequestFixRun run) { return repository.save(run); }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PullRequestFixRun reserveAutomaticFixRun(PullRequestAnalysisRun analysisRun) {
        return repository.save(PullRequestFixRun.builder()
                .analysisRun(analysisRun)
                .requestedBy(analysisRun.getRequestedBy())
                .build());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(UUID id, String code, String message) {
        PullRequestFixRun run = require(id);
        run.setStatus(FixRunStatus.FAILED);
        run.setCompletedAt(Instant.now());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PullRequestFixRun apply(UUID id, io.autoint.service.gateway.GatewayFixGenerationClient.FixRunResponse response) {
        PullRequestFixRun run = require(id);
        run.setGatewayRunId(response.fixId());
        run.setStatus(parseStatus(response.status()));
        if (isTerminal(run.getStatus())) {
            run.setCompletedAt(Instant.now());
        }
        return run;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void applyCallback(UUID id, FixCallbackRequest request) {
        PullRequestFixRun run = require(id);
        if (isTerminal(run.getStatus())) {
            return;
        }
        run.setGatewayRunId(request.fixId());
        run.setStatus(parseStatus(request.status()));
        if (isTerminal(run.getStatus())) {
            run.setCompletedAt(Instant.now());
        }
    }

    @Transactional(readOnly = true)
    public PullRequestFixRun require(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Fix run not found: " + id));
    }

    public FixRunResponse toResponse(PullRequestFixRun run) {
        return FixRunResponse.builder().id(run.getId())
                .downstreamServiceId(run.getDownstreamServiceId()).status(run.getStatus().name())
                .createdAt(run.getCreatedAt()).completedAt(run.getCompletedAt()).build();
    }

    private static FixRunStatus parseStatus(String status) {
        return switch (status == null ? "" : status.toLowerCase()) {
            case "awaiting_input", "paused", "interrupted" -> FixRunStatus.AWAITING_INPUT;
            case "completed", "accepted", "success" -> FixRunStatus.COMPLETED;
            case "cancelled", "canceled" -> FixRunStatus.CANCELLED;
            case "failed", "error" -> FixRunStatus.FAILED;
            default -> FixRunStatus.RUNNING;
        };
    }
    private static boolean isTerminal(FixRunStatus status) {
        return status == FixRunStatus.COMPLETED || status == FixRunStatus.FAILED || status == FixRunStatus.CANCELLED;
    }
}
