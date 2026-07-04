package io.autoint.service.pullrequest.workflow;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.autoint.dto.pullrequest.ProjectFixRunDetailResponse;
import io.autoint.dto.pullrequest.ProjectFixRunMetadataResponse;
import io.autoint.entity.PullRequest;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.entity.PullRequestFixRun;
import io.autoint.entity.Repo;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.pullrequest.PullRequestFixRunRepository;
import io.autoint.service.gateway.GatewayFixGenerationClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectFixRunQueryService {
    private final PullRequestFixRunRepository repository;
    private final GatewayFixGenerationClient gatewayFixGenerationClient;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<ProjectFixRunMetadataResponse> list(UUID projectId) {
        return repository.findByAnalysisRunProjectIdOrderByCreatedAtDesc(projectId).stream()
                .map(this::toMetadata)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectFixRunDetailResponse get(UUID projectId, UUID fixRunId) {
        PullRequestFixRun run = repository.findByIdAndAnalysisRunProjectId(fixRunId, projectId)
                .orElseThrow(() -> new NotFoundException("Fix run not found: " + fixRunId));
        ProjectFixRunMetadataResponse metadata = toMetadata(run);
        GatewayFixGenerationClient.FixRunResponse gatewayResponse = null;
        String gatewayError = null;
        try {
            gatewayResponse = gatewayFixGenerationClient.get(fixRunId.toString());
        } catch (RuntimeException ex) {
            gatewayError = ex.getMessage();
            log.warn("Fix run gateway state lookup failed. fixRunId={}, reason={}", fixRunId, ex.getMessage());
        }
        JsonNode gatewayState = (gatewayResponse != null && gatewayResponse.state() != null)
                ? gatewayResponse.state()
                : buildFallbackState(run);
        JsonNode gatewayInterrupt = (gatewayResponse != null && gatewayResponse.interrupt() != null)
                ? gatewayResponse.interrupt()
                : parseJson(run.getInterruptPayload());
        return ProjectFixRunDetailResponse.builder()
                .metadata(metadata)
                .gatewayState(gatewayState)
                .gatewayInterrupt(gatewayInterrupt)
                .gatewayStatus(gatewayResponse == null ? null : gatewayResponse.status())
                .gatewayFixId(gatewayResponse == null ? null : gatewayResponse.fixId())
                .gatewayStateUnavailable(gatewayResponse == null)
                .gatewayError(gatewayError)
                .build();
    }

    private JsonNode buildFallbackState(PullRequestFixRun run) {
        ObjectNode node = objectMapper.createObjectNode();
        if (run.getFormattedPatch() != null)
            node.put("formatted_patch", run.getFormattedPatch());
        if (run.getGeneratedPatch() != null)
            node.put("generated_patch", run.getGeneratedPatch());
        if (run.getPatchExplanation() != null)
            node.put("patch_explanation", run.getPatchExplanation());
        if (run.getConfidence() != null)
            node.put("confidence_score", run.getConfidence());
        if (run.getResultPrUrl() != null)
            node.put("pr_url", run.getResultPrUrl());
        if (run.getResultPrNumber() != null)
            node.put("pr_number", run.getResultPrNumber());
        if (run.getResultBranch() != null)
            node.put("branch_name", run.getResultBranch());
        return node.isEmpty() ? null : node;
    }

    private JsonNode parseJson(String value) {
        if (value == null || value.isBlank())
            return null;
        try {
            return objectMapper.readTree(value);
        } catch (Exception ex) {
            log.warn("Failed to parse stored JSON payload: {}", ex.getMessage());
            return null;
        }
    }

    private ProjectFixRunMetadataResponse toMetadata(PullRequestFixRun run) {
        PullRequestAnalysisRun analysisRun = run.getAnalysisRun();
        PullRequest pr = analysisRun.getPullRequest();
        Repo sourceRepo = pr.getRepo();
        Repo targetRepo = run.getTargetRepo();
        return ProjectFixRunMetadataResponse.builder()
                .id(run.getId())
                .status(run.getStatus().name())
                .downstreamServiceId(run.getDownstreamServiceId())
                .analysisRunId(analysisRun.getId())
                .prId(pr.getId())
                .prNumber(String.valueOf(pr.getPrNumber()))
                .prTitle(pr.getTitle())
                .repositoryName(sourceRepo.getName())
                .repositoryFullName(sourceRepo.getFullName())
                .targetRepositoryName(targetRepo == null ? null : targetRepo.getName())
                .targetRepositoryFullName(targetRepo == null ? null : targetRepo.getFullName())
                .errorCode(run.getErrorCode())
                .errorMessage(run.getErrorMessage())
                .createdAt(run.getCreatedAt())
                .startedAt(run.getStartedAt())
                .completedAt(run.getCompletedAt())
                .build();
    }
}
