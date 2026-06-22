package io.autoint.service.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.autoint.config.GatewayProperties;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class GatewayDiffAnalysisClient {
    private final RestClient client;

    public GatewayDiffAnalysisClient(GatewayProperties properties) {
        client = GatewayClientSupport.create(properties.getBaseUrl(), properties.getConnectTimeout(),
                properties.getAnalysisTimeout());
    }

    public DiffAnalyzeResponse submit(DiffAnalyzeRequest request) {
        try {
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

    public record PullRequestMetadata(@JsonProperty("pr_number") String prNumber,
            @JsonProperty("pr_title") String prTitle, @JsonProperty("repo_name") String repoName,
            @JsonProperty("repo_url") String repoUrl, @JsonProperty("base_branch") String baseBranch,
            @JsonProperty("head_branch") String headBranch, @JsonProperty("commit_sha") String commitSha,
            @JsonProperty("statuses_url") String statusesUrl) {}

    public record DiffAnalyzeRequest(@JsonProperty("diff_content") String diffContent,
            @JsonProperty("pr_metadata") PullRequestMetadata prMetadata,
            @JsonProperty("related_repository_ids") List<String> relatedRepositoryIds,
            @JsonProperty("analysis_run_id") UUID analysisRunId,
            @JsonProperty("analysis_instructions") String analysisInstructions,
            @JsonProperty("preferred_review_style") String preferredReviewStyle,
            @JsonProperty("include_security_review") boolean includeSecurityReview) {}

    public record DiffAnalyzeResponse(String status, String message, @JsonProperty("task_id") String taskId) {}

    public record AnalysisTaskResponse(String status, @JsonProperty("task_id") String taskId,
            JsonNode report, JsonNode error) {}
}
