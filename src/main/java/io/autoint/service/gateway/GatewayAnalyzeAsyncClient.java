package io.autoint.service.gateway;

import java.net.SocketTimeoutException;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.ResourceAccessException;

import com.fasterxml.jackson.annotation.JsonProperty;

import io.autoint.config.GatewayProperties;
import lombok.extern.slf4j.Slf4j;

/**
 * Gateway client for triggering async dependency-mapper analysis on
 * newly-attached repos.
 *
 * <p>
 * POSTs an {@link AsyncAnalyzeRequest} to
 * {@code POST /api/v1/dependency-mapper/analyze-async}. The caller must ensure
 * this is invoked only after the DB transaction has committed, such as from
 * {@code ProjectReposUpdatedEventListener}.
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

	public void submitAsyncAnalysisFireAndForget(AsyncAnalyzeRequest request) {
		try {
			log.info("Dispatching async analysis to gateway. analysisRunId={}, projectId={}, repoCount={}",
					request.analysisRunId(), request.projectId(), request.repos().size());
			client.post()
					.uri(ANALYZE_ASYNC_PATH)
					.body(request)
					.exchange((response, body) -> null);
			log.info("Async analysis dispatch accepted by gateway. analysisRunId={}, projectId={}, repoCount={}",
					request.analysisRunId(), request.projectId(), request.repos().size());
		} catch (ResourceAccessException ex) {
			if (isReadTimeout(ex)) {
				log.info(
						"Async analysis dispatch acknowledgement timed out; waiting for callback. analysisRunId={}, projectId={}, repoCount={}",
						request.analysisRunId(), request.projectId(), request.repos().size());
				return;
			}
			throw GatewayClientSupport.translate("Dependency analysis dispatch", ex);
		} catch (RestClientException ex) {
			throw GatewayClientSupport.translate("Dependency analysis dispatch", ex);
		}
	}

	private boolean isReadTimeout(Throwable ex) {
		Throwable current = ex;
		while (current != null) {
			if (current instanceof SocketTimeoutException
					&& current.getMessage() != null
					&& current.getMessage().toLowerCase().contains("read timed out")) {
				return true;
			}
			current = current.getCause();
		}
		return false;
	}

	// -------------------------------------------------------------------------
	// Request / inner records
	// -------------------------------------------------------------------------

	public record AsyncRepo(
			@JsonProperty("repo_id") String repoId,
			@JsonProperty("repo_name") String repoName,
			@JsonProperty("repo_url") String repoUrl,
			@JsonProperty("github_token") String githubToken,
			@JsonProperty("base_branch") String baseBranch) {
	}

	public record AsyncAnalyzeRequest(
			@JsonProperty("analysis_id") UUID analysisRunId,
			List<AsyncRepo> repos,
			@JsonProperty("project_id") String projectId,
			@JsonProperty("caller_callback_url") String callerCallbackUrl) {
	}
}
