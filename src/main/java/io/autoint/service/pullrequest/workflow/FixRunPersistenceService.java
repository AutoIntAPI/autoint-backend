package io.autoint.service.pullrequest.workflow;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.autoint.dto.pullrequest.FixRunResponse;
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
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PullRequestFixRun save(PullRequestFixRun run) { return repository.save(run); }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(UUID id, String code, String message) {
        PullRequestFixRun run = require(id);
        run.setStatus(FixRunStatus.FAILED); run.setErrorCode(code); run.setErrorMessage(message);
        run.setCompletedAt(Instant.now());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PullRequestFixRun apply(UUID id, io.autoint.service.gateway.GatewayFixGenerationClient.FixRunResponse response) {
        PullRequestFixRun run = require(id);
        run.setGatewayRunId(response.runId());
        run.setStatus(switch (response.status() == null ? "" : response.status().toLowerCase()) {
            case "awaiting_input", "paused", "interrupted" -> FixRunStatus.AWAITING_INPUT;
            case "completed", "accepted", "success" -> FixRunStatus.COMPLETED;
            case "failed", "error" -> FixRunStatus.FAILED;
            default -> FixRunStatus.RUNNING;
        });
        JsonNode state = response.state();
        run.setInterruptPayload(json(response.interrupt()));
        if (state != null) {
            run.setGeneratedPatch(text(state, "generated_patch"));
            run.setFormattedPatch(text(state, "formatted_patch"));
            run.setPatchExplanation(text(state, "patch_explanation"));
            if (state.path("confidence_score").isNumber()) run.setConfidence(state.path("confidence_score").asDouble());
            run.setValidationPayload(json(state));
            run.setResultPrUrl(text(state, "pr_url"));
            if (state.path("pr_number").isInt()) run.setResultPrNumber(state.path("pr_number").asInt());
            run.setResultBranch(text(state, "branch_name"));
            run.setResultCommitSha(text(state, "commit_sha"));
            if (state.path("retry_count").isInt()) run.setRetryCount(state.path("retry_count").asInt());
        }
        if (run.getStatus() == FixRunStatus.COMPLETED || run.getStatus() == FixRunStatus.FAILED) {
            run.setCompletedAt(Instant.now());
        }
        return run;
    }

    @Transactional(readOnly = true)
    public PullRequestFixRun require(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Fix run not found: " + id));
    }

    public FixRunResponse toResponse(PullRequestFixRun run) {
        return FixRunResponse.builder().id(run.getId()).gatewayRunId(run.getGatewayRunId())
                .downstreamServiceId(run.getDownstreamServiceId()).status(run.getStatus().name())
                .interruptPayload(run.getInterruptPayload()).generatedPatch(run.getGeneratedPatch())
                .formattedPatch(run.getFormattedPatch()).patchExplanation(run.getPatchExplanation())
                .confidence(run.getConfidence()).validationPayload(run.getValidationPayload())
                .resultPrUrl(run.getResultPrUrl()).resultPrNumber(run.getResultPrNumber())
                .errorCode(run.getErrorCode()).errorMessage(run.getErrorMessage())
                .createdAt(run.getCreatedAt()).completedAt(run.getCompletedAt()).build();
    }

    private String json(JsonNode node) {
        if (node == null || node.isNull()) return null;
        try { return objectMapper.writeValueAsString(node); }
        catch (JsonProcessingException ex) { return null; }
    }
    private static String text(JsonNode node, String field) {
        return node.path(field).isNull() || node.path(field).isMissingNode() ? null : node.path(field).asText();
    }
}
