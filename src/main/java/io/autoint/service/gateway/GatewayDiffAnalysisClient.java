package io.autoint.service.gateway;

import java.util.List;
import java.util.UUID;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import io.autoint.config.GatewayProperties;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class GatewayDiffAnalysisClient {
    private final RestClient client;

    public GatewayDiffAnalysisClient(GatewayProperties properties) {
        client = GatewayClientSupport.create(properties.getBaseUrl(), properties.getConnectTimeout(),
                properties.getAnalysisTimeout());
    }

    public DiffAnalyzeResponse submit(DiffAnalyzeRequest request) {
        try {
            log.info(
                    "Submitting diff analysis to gateway. projectId={}, analysisId={}, repo={}, prNumber={}, diffUrl={}, relatedRepoCount={}",
                    request.projectId(),
                    request.analysisId(),
                    request.prMetadata() == null ? null : request.prMetadata().repoName(),
                    request.prMetadata() == null ? null : request.prMetadata().prNumber(),
                    request.diffUrl(),
                    request.relatedRepositories() == null ? 0 : request.relatedRepositories().size());
            return client.post().uri("/api/v1/diff-engine/diff-analyze").body(request)
                    .retrieve().body(DiffAnalyzeResponse.class);
        } catch (RestClientException ex) {
            throw GatewayClientSupport.translate("Diff analysis", ex);
        }
    }

    public AnalysisTaskResponse getTask(String taskId) {
        try {
            return client.get().uri("/api/v1/diff-engine/tasks/{taskId}", taskId)
                    .retrieve().body(AnalysisTaskResponse.class);
        } catch (RestClientException ex) {
            throw GatewayClientSupport.translate("Analysis task lookup", ex);
        }
    }

    public List<ApiChangeRecord> getApiChangesByAnalysis(UUID analysisId) {
        if (analysisId == null) {
            return List.of();
        }
        try {
            List<ApiChangeRecord> result = client.get()
                    .uri("/api/v1/diff-engine/analyses/{analysisId}/changes", analysisId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            return result == null ? List.of() : result;
        } catch (RestClientException ex) {
            throw GatewayClientSupport.translate("API changes lookup", ex);
        }
    }

    public record PullRequestMetadata(@JsonProperty("pr_number") String prNumber,
            @JsonProperty("pr_title") String prTitle, @JsonProperty("repo_name") String repoName,
            @JsonProperty("repo_url") String repoUrl, @JsonProperty("base_branch") String baseBranch,
            @JsonProperty("head_branch") String headBranch, @JsonProperty("commit_sha") String commitSha,
            @JsonProperty("statuses_url") String statusesUrl) {
    }

    public record RelatedRepository(@JsonProperty("repo_id") String repoId,
            @JsonProperty("repo_name") String repoName,
            @JsonProperty("repo_url") String repoUrl,
            @JsonProperty("github_token") String githubToken,
            @JsonProperty("base_branch") String baseBranch) {
    }

    public record DiffAnalyzeRequest(@JsonProperty("diff_url") String diffUrl,
            @JsonProperty("github_token") String githubToken,
            @JsonProperty("pr_metadata") PullRequestMetadata prMetadata,
            @JsonProperty("related_repositories") List<RelatedRepository> relatedRepositories,
            @JsonProperty("project_id") UUID projectId,
            @JsonProperty("analysis_id") UUID analysisId,
            @JsonProperty("fix_id") UUID fixId,
            @JsonProperty("caller_callback_url") String callerCallbackUrl,
            @JsonProperty("analysis_instructions") String analysisInstructions,
            @JsonProperty("preferred_review_style") String preferredReviewStyle,
            @JsonProperty("include_security_review") boolean includeSecurityReview,
            @JsonProperty("automatic_fix") boolean automaticFix) {
    }

    public record DiffAnalyzeResponse(String status, String message, @JsonProperty("task_id") String taskId,
            @JsonProperty("analysis_id") String analysisId) {
    }

    public record AnalysisTaskResponse(String status, @JsonProperty("analysis_id") String analysisId,
            JsonNode report, JsonNode error) {
    }

    public record ApiChangeRecord(
            String id,
            @JsonProperty("change_type") String changeType,
            @JsonProperty("change_degree") String changeDegree,
            @JsonProperty("method") String method,
            @JsonProperty("endpoint_url") String endpointUrl,
            @JsonProperty("description") String description,
            @JsonProperty("file_path") String filePath,
            @JsonProperty("line_number") Integer lineNumber,
            @JsonProperty("service_name") String serviceName,
            @JsonProperty("old_request_schema") Object oldRequestSchema,
            @JsonProperty("new_request_schema") Object newRequestSchema,
            @JsonProperty("old_response_schema") Object oldResponseSchema,
            @JsonProperty("new_response_schema") Object newResponseSchema) {
    }
}
