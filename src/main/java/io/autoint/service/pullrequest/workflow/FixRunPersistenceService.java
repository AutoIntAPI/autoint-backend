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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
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
        run.setErrorCode(code);
        run.setErrorMessage(message);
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
        log.info("Processing fix callback. runId={}, gatewayFixId={}, status={}", id, request.fixId(), request.status());
        PullRequestFixRun run = require(id);
        if (isTerminal(run.getStatus())) {
            log.info("Fix run is already terminal. Ignoring callback. runId={}, currentStatus={}", id, run.getStatus());
            return;
        }
        run.setGatewayRunId(request.fixId());
        FixRunStatus newStatus = parseStatus(request.status());
        run.setStatus(newStatus);
        if (run.getStartedAt() == null) {
            run.setStartedAt(Instant.now());
        }
        
        if (request.state() != null) {
            com.fasterxml.jackson.databind.JsonNode state = request.state();
            if (state.has("generated_patch") && !state.get("generated_patch").isNull()) {
                run.setGeneratedPatch(state.get("generated_patch").asText());
            }
            if (state.has("formatted_patch") && !state.get("formatted_patch").isNull()) {
                run.setFormattedPatch(state.get("formatted_patch").asText());
            }
            if (state.has("patch_explanation") && !state.get("patch_explanation").isNull()) {
                run.setPatchExplanation(state.get("patch_explanation").asText());
            }
            if (state.has("confidence_score") && !state.get("confidence_score").isNull()) {
                run.setConfidence(state.get("confidence_score").asDouble());
            }
            if (state.has("pr_url") && !state.get("pr_url").isNull()) {
                run.setResultPrUrl(state.get("pr_url").asText());
            }
            if (state.has("pr_number") && !state.get("pr_number").isNull()) {
                run.setResultPrNumber(state.get("pr_number").asInt());
            }
            if (state.has("branch_name") && !state.get("branch_name").isNull()) {
                run.setResultBranch(state.get("branch_name").asText());
            }
            if (state.has("result_commit_sha") && !state.get("result_commit_sha").isNull()) {
                run.setResultCommitSha(state.get("result_commit_sha").asText());
            }
        }
        
        if (request.interrupt() != null) {
            run.setInterruptPayload(request.interrupt().toString());
        }

        if (request.error() != null && !request.error().isNull()) {
            run.setErrorCode(extractErrorCode(request.error()));
            run.setErrorMessage(extractErrorMessage(request.error()));
        }

        if (isTerminal(run.getStatus())) {
            run.setCompletedAt(Instant.now());
            log.info("Fix run reached terminal status from callback. runId={}, status={}, completedAt={}", id, run.getStatus(), run.getCompletedAt());
        }
    }

    @Transactional(readOnly = true)
    public PullRequestFixRun require(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Fix run not found: " + id));
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public PullRequestFixRun requireDetailed(UUID id) {
        return repository.findDetailedById(id).orElseThrow(() -> new NotFoundException("Fix run not found: " + id));
    }

    public FixRunResponse toResponse(PullRequestFixRun run) {
        return FixRunResponse.builder().id(run.getId())
                .downstreamServiceId(run.getDownstreamServiceId()).status(run.getStatus().name())
                .errorCode(run.getErrorCode()).errorMessage(run.getErrorMessage())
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

    private static String extractErrorCode(com.fasterxml.jackson.databind.JsonNode error) {
        if (error.hasNonNull("code")) {
            return error.get("code").asText();
        }
        if (error.hasNonNull("error")) {
            return error.get("error").asText();
        }
        return null;
    }

    private static String extractErrorMessage(com.fasterxml.jackson.databind.JsonNode error) {
        if (error.hasNonNull("message")) {
            return error.get("message").asText();
        }
        if (error.hasNonNull("detail")) {
            return error.get("detail").asText();
        }
        if (error.isTextual()) {
            return error.asText();
        }
        return error.toString();
    }
}
