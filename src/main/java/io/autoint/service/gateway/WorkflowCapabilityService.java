package io.autoint.service.gateway;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import io.autoint.config.GatewayProperties;
import io.autoint.dto.pullrequest.WorkflowCapabilitiesResponse;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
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
        CachedCapabilities current = cached;
        if (current != null && current.checkedAt().plus(CACHE_TTL).isAfter(Instant.now())) {
            log.debug("Returning cached workflow capabilities. checkedAt={}, analysisAvailable={}, fixAvailable={}",
                    current.checkedAt(), current.value().analysisAvailable(), current.value().fixAvailable());
            return current.value();
        }
        WorkflowCapabilitiesResponse checked = checkGateway();
        cached = new CachedCapabilities(checked, Instant.now());
        log.info("Workflow capabilities refreshed. analysisAvailable={}, fixAvailable={}, reason={}",
                checked.analysisAvailable(), checked.fixAvailable(), checked.reason());
        return checked;
    }

    public void requireAnalysis() {
        WorkflowCapabilitiesResponse value = getCapabilities();
        if (!value.analysisAvailable()) throw internalServerError(value.reason());
    }

    public void requireFix() {
        WorkflowCapabilitiesResponse value = getCapabilities();
        if (!value.fixAvailable()) throw internalServerError(value.reason());
    }

    private ResponseStatusException internalServerError(String reason) {
        return new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, reason);
    }

    private WorkflowCapabilitiesResponse checkGateway() {
        try {
            log.debug("Checking gateway workflow capabilities via health endpoints.");
            boolean analysisHealthy = healthy("/api/v1/diff-engine/health")
                    && healthy("/api/v1/dependency-mapper/health");
            boolean fixHealthy = healthyAny(List.of(
                    "/api/v1/fix-generation/health",
                    "/api/v1/fix-generation"));
            String reason = analysisHealthy || fixHealthy ? null : "Gateway downstream services are unavailable.";
            return new WorkflowCapabilitiesResponse(analysisHealthy, fixHealthy, reason);
        } catch (RestClientException ex) {
            log.warn("Gateway capability check failed: {}", ex.getMessage());
            return new WorkflowCapabilitiesResponse(false, false, "The gateway is unavailable.");
        }
    }

    private boolean healthy(String path) {
        try {
            boolean healthy = client.get().uri(path).retrieve().toBodilessEntity().getStatusCode().is2xxSuccessful();
            log.debug("Gateway health check completed. path={}, healthy={}", path, healthy);
            return healthy;
        } catch (RestClientException ex) {
            log.debug("Gateway health check failed. path={}, reason={}", path, ex.getMessage());
            return false;
        }
    }

    private boolean healthyAny(List<String> paths) {
        for (String path : paths) {
            if (healthy(path)) {
                return true;
            }
        }
        return false;
    }

    private record CachedCapabilities(WorkflowCapabilitiesResponse value, Instant checkedAt) {}
}
