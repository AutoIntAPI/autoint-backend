package io.autoint.service.gateway;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import io.autoint.config.GatewayProperties;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class GatewayFixGenerationClient {
    private final RestClient client;

    public GatewayFixGenerationClient(GatewayProperties properties) {
        client = GatewayClientSupport.create(properties.getBaseUrl(), properties.getConnectTimeout(),
                properties.getFixTimeout());
    }

    public FixRunResponse start(FixRunRequest request) {
        try {
            return client.post().uri("/api/v1/fix-generation/fixes/run").body(request)
                    .retrieve().body(FixRunResponse.class);
        } catch (RestClientException ex) {
            throw GatewayClientSupport.translate("Fix generation", ex);
        }
    }

    public FixRunResponse get(String fixId) {
        try {
            return client.get().uri("/api/v1/fix-generation/fixes/{fixId}", fixId)
                    .retrieve().body(FixRunResponse.class);
        } catch (RestClientException ex) {
            throw GatewayClientSupport.translate("Fix run lookup", ex);
        }
    }

    public FixRunResponse resume(String fixId, FixResumeRequest request) {
        try {
            log.info("Resuming fix run. fixId={}, request={}", fixId, request);
            return client.post().uri("/api/v1/fix-generation/fixes/{fixId}/resume", fixId).body(request)
                    .retrieve().body(FixRunResponse.class);
        } catch (RestClientException ex) {
            throw GatewayClientSupport.translate("Fix workflow resume", ex);
        }
    }

    public record FixRunRequest(@JsonProperty("project_id") String projectId,
            @JsonProperty("analysis_id") String analysisId,
            @JsonProperty("fix_id") String fixId,
            @JsonProperty("pr_id") String prId,
            @JsonProperty("callback_url") String callbackUrl,
            @JsonProperty("caller_callback_url") String callerCallbackUrl,
            @JsonProperty("downstream_service_id") String downstreamServiceId,
            @JsonProperty("api_changes") Map<String, Object> apiChanges,
            List<String> dependencies, @JsonProperty("affected_files") List<String> affectedFiles,
            @JsonProperty("target_repository_url") String targetRepositoryUrl,
            @JsonProperty("github_access_token") String githubAccessToken,
            @JsonProperty("base_branch") String baseBranch, @JsonProperty("max_retries") int maxRetries,
            @JsonProperty("min_confidence_score") double minConfidenceScore,
            @JsonProperty("allow_fallback_confidence") boolean allowFallbackConfidence,
            @JsonProperty("max_ai_calls_per_run") Integer maxAiCallsPerRun,
            @JsonProperty("score_confidence") boolean scoreConfidence,
            @JsonProperty("interactive_review_enabled") boolean interactiveReviewEnabled,
            @JsonProperty("semantic_review_enabled") boolean semanticReviewEnabled,
            @JsonProperty("semantic_min_confidence_score") double semanticMinConfidenceScore) {
    }

    public record FixResumeRequest(String decision, String notes,
            @JsonProperty("github_access_token") String githubAccessToken) {
    }

    public record FixRunResponse(@JsonProperty("fix_id") String fixId, String status,
            JsonNode interrupt, JsonNode state) {
    }
}
