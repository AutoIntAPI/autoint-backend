package io.autoint.service.gateway;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.autoint.config.GatewayProperties;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Gateway client for triggering async dependency-mapper analysis on newly-attached repos.
 *
 * <p>POSTs an {@link AsyncAnalyzeRequest} to
 * {@code POST /api/v1/dependency-mapper/analyze-async} and swallows any errors
 * (fire-and-forget). The caller must ensure this is invoked only after the DB
 * transaction has committed (see {@code RepoAsyncAnalysisEventListener}).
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

    /**
     * Submits repositories for async dependency analysis. Errors are logged and swallowed.
     */
    public void submitAsyncAnalysis(AsyncAnalyzeRequest request) {
        try {
            log.info("Dispatching async analysis to gateway. projectId={}, repoCount={}",
                    request.projectId(), request.repos().size());
            client.post()
                    .uri(ANALYZE_ASYNC_PATH)
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Async analysis dispatched. projectId={}, repoCount={}",
                    request.projectId(), request.repos().size());
        } catch (RestClientException ex) {
            log.warn("Failed to dispatch async analysis to gateway. projectId={}, repoCount={}, reason={}",
                    request.projectId(), request.repos().size(), ex.getMessage());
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
            List<AsyncRepo> repos,
            @JsonProperty("project_id") String projectId) {}
}
