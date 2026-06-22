package io.autoint.service.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import io.autoint.config.GatewayProperties;
import io.autoint.dto.pullrequest.WorkflowCapabilitiesResponse;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class WorkflowCapabilityService {
    private static final Duration CACHE_TTL = Duration.ofMinutes(1);
    private final GatewayProperties properties;
    private final RestClient client;
    private volatile CachedCapabilities cached;

    public WorkflowCapabilityService(GatewayProperties properties) {
        this.properties = properties;
        this.client = GatewayClientSupport.create(properties.getBaseUrl(), properties.getConnectTimeout(),
                properties.getAnalysisTimeout());
    }

    public WorkflowCapabilitiesResponse getCapabilities() {
        if (!properties.isManualWorkflowsEnabled()) {
            return new WorkflowCapabilitiesResponse(false, false, "Manual workflows are disabled by configuration.");
        }
        CachedCapabilities current = cached;
        if (current != null && current.checkedAt().plus(CACHE_TTL).isAfter(Instant.now())) return current.value();
        WorkflowCapabilitiesResponse checked = checkGateway();
        cached = new CachedCapabilities(checked, Instant.now());
        return checked;
    }

    public void requireAnalysis() {
        WorkflowCapabilitiesResponse value = getCapabilities();
        if (!value.analysisAvailable()) throw new io.autoint.exception.GatewayServiceException(
                org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, value.reason());
    }

    public void requireFix() {
        WorkflowCapabilitiesResponse value = getCapabilities();
        if (!value.fixAvailable()) throw new io.autoint.exception.GatewayServiceException(
                org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, value.reason());
    }

    private WorkflowCapabilitiesResponse checkGateway() {
        try {
            JsonNode paths = client.get().uri("/openapi.json").retrieve().body(JsonNode.class).path("paths");
            boolean analysisPaths = paths.has("/api/v1/diff-engine/diff-analyze")
                    && paths.has("/api/v1/diff-engine/tasks/{task_id}")
                    && paths.has("/api/v1/diff-engine/analyses/{analysis_run_id}/callback");
            boolean fixPaths = paths.has("/api/v1/fix-generation/fixes/run")
                    && paths.has("/api/v1/fix-generation/fixes/{run_id}")
                    && paths.has("/api/v1/fix-generation/fixes/{run_id}/resume");
            if (!analysisPaths && !fixPaths) {
                return new WorkflowCapabilitiesResponse(false, false,
                        "The gateway has not deployed the required workflow contracts.");
            }
            boolean analysisHealthy = analysisPaths && healthy("/api/v1/diff-engine/health")
                    && healthy("/api/v1/dependency-mapper/health");
            boolean fixHealthy = fixPaths && healthy("/api/v1/fix-generation");
            String reason = analysisHealthy || fixHealthy ? null : "Gateway downstream services are unavailable.";
            return new WorkflowCapabilitiesResponse(analysisHealthy, fixHealthy, reason);
        } catch (RestClientException | NullPointerException ex) {
            return new WorkflowCapabilitiesResponse(false, false, "The gateway is unavailable.");
        }
    }

    private boolean healthy(String path) {
        try {
            return client.get().uri(path).retrieve().toBodilessEntity().getStatusCode().is2xxSuccessful();
        } catch (RestClientException ex) {
            return false;
        }
    }

    private record CachedCapabilities(WorkflowCapabilitiesResponse value, Instant checkedAt) {}
}
