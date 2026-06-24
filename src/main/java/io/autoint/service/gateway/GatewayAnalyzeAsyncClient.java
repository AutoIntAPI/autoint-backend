package io.autoint.service.gateway;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.autoint.config.GatewayProperties;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Gateway client for triggering async dependency-mapper analysis on newly-attached repos.
 *
 * <p>POSTs an {@link AsyncAnalyzeRequest} to
 * {@code POST /api/v1/dependency-mapper/analyze-async}. The caller must ensure
 * this is invoked only after the DB transaction has committed (see
 * {@code RepoAsyncAnalysisEventListener}).
 */
@Service
@Slf4j
public class GatewayAnalyzeAsyncClient {

    private static final String ANALYZE_ASYNC_PATH = "/api/v1/dependency-mapper/analyze-async";

    private final RestClient client;

    public GatewayAnalyzeAsyncClient(GatewayProperties properties) {
        client = GatewayClientSupport.create(
                properties.getBaseUrl(),
                properties.getConnectTimeout(),
                properties.getAnalysisTimeout());
    }

    public void submitAsyncAnalysis(AsyncAnalyzeRequest request) {
        try {
            log.info("Dispatching async analysis to gateway. analysisRunId={}, projectId={}, repoCount={}",
                    request.analysisRunId(), request.projectId(), request.repos().size());
            client.post()
                    .uri(ANALYZE_ASYNC_PATH)
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Async analysis dispatched. analysisRunId={}, projectId={}, repoCount={}",
                    request.analysisRunId(), request.projectId(), request.repos().size());
        } catch (org.springframework.web.client.RestClientException ex) {
            throw GatewayClientSupport.translate("Dependency analysis dispatch", ex);
        }
    }

    // -------------------------------------------------------------------------
    // Request / inner records
    // -------------------------------------------------------------------------

    public record AsyncRepo(
            @JsonProperty("repo_id")      String repoId,
            @JsonProperty("repo_name")    String repoName,
            @JsonProperty("repo_url")     String repoUrl,
            @JsonProperty("github_token") String githubToken,
            @JsonProperty("base_branch")  String baseBranch) {}

    public record AsyncAnalyzeRequest(
            @JsonProperty("analysis_run_id") UUID analysisRunId,
            List<AsyncRepo> repos,
            @JsonProperty("project_id") String projectId) {}
}
