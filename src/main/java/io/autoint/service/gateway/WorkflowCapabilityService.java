package io.autoint.service.gateway;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
            log.debug(
                    "Returning cached workflow capabilities. checkedAt={}, analysisAvailable={}, fixAvailable={}, analysisReason={}, fixReason={}",
                    current.checkedAt(), current.value().analysisAvailable(), current.value().fixAvailable(),
                    current.value().analysisReason(), current.value().fixReason());
            return current.value();
        }
        return refreshCapabilities();
    }

    public void requireAnalysis() {
        WorkflowCapabilitiesResponse value = getCapabilities();
        if (!value.analysisAvailable()) {
            value = refreshCapabilities();
        }
        if (!value.analysisAvailable()) throw internalServerError(value.analysisReason());
    }

    public void requireFix() {
        WorkflowCapabilitiesResponse value = getCapabilities();
        if (!value.fixAvailable()) {
            value = refreshCapabilities();
        }
        if (!value.fixAvailable()) throw internalServerError(value.fixReason());
    }

    private ResponseStatusException internalServerError(String reason) {
        return new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, reason);
    }

    private WorkflowCapabilitiesResponse refreshCapabilities() {
        WorkflowCapabilitiesResponse checked = checkGateway();
        cached = new CachedCapabilities(checked, Instant.now());
        log.info(
                "Workflow capabilities refreshed. analysisAvailable={}, fixAvailable={}, reason={}, analysisReason={}, fixReason={}",
                checked.analysisAvailable(), checked.fixAvailable(), checked.reason(),
                checked.analysisReason(), checked.fixReason());
        return checked;
    }

    private WorkflowCapabilitiesResponse checkGateway() {
        try {
            log.debug("Checking gateway workflow capabilities via health endpoints.");
            HealthResult diffHealth = healthy("/api/v1/diff-engine/health", true);
            HealthResult dependencyHealth = healthy("/api/v1/dependency-mapper/health", true);
            List<HealthResult> analysisResults = List.of(diffHealth, dependencyHealth);
            boolean analysisHealthy = analysisResults.stream().allMatch(HealthResult::healthy);
            String analysisReason = analysisHealthy ? null : failureReason("Analysis", analysisResults);

            List<HealthResult> fixResults = healthyAll(List.of(
                    "/api/v1/fix-generation/health",
                    "/api/v1/fix-generation"), false);
            boolean fixHealthy = fixResults.stream().anyMatch(HealthResult::healthy);
            String fixReason = fixHealthy ? null : failureReason("Fix generation", fixResults);
            if (!fixHealthy) {
                log.warn("Gateway fix capability check failed. reason={}", fixReason);
            }

            String reason = summaryReason(analysisReason, fixReason);
            return new WorkflowCapabilitiesResponse(analysisHealthy, fixHealthy, reason, analysisReason, fixReason);
        } catch (RestClientException ex) {
            log.warn("Gateway capability check failed: {}", ex.getMessage());
            String reason = "The gateway is unavailable: " + ex.getMessage();
            return new WorkflowCapabilitiesResponse(false, false, reason, reason, reason);
        }
    }

    private HealthResult healthy(String path, boolean warnOnFailure) {
        try {
            ResponseEntity<Void> response = client.get().uri(path).retrieve().toBodilessEntity();
            boolean healthy = response.getStatusCode().is2xxSuccessful();
            if (healthy) {
                log.debug("Gateway health check completed. path={}, healthy=true, status={}",
                        path, response.getStatusCode());
                return new HealthResult(path, true, null);
            }
            String reason = "Gateway health endpoint " + path + " returned " + response.getStatusCode();
            logFailure(path, reason, warnOnFailure);
            return new HealthResult(path, false, reason);
        } catch (RestClientException ex) {
            String reason = "Gateway health endpoint " + path + " failed: " + ex.getMessage();
            logFailure(path, ex.getMessage(), warnOnFailure);
            return new HealthResult(path, false, reason);
        }
    }

    private void logFailure(String path, String reason, boolean warnOnFailure) {
        if (warnOnFailure) {
            log.warn("Gateway health check failed. path={}, reason={}", path, reason);
        } else {
            log.debug("Gateway health check failed. path={}, reason={}", path, reason);
        }
    }

    private List<HealthResult> healthyAll(List<String> paths, boolean warnOnFailure) {
        return paths.stream().map(path -> healthy(path, warnOnFailure)).toList();
    }

    private String failureReason(String capability, List<HealthResult> results) {
        String detail = results.stream()
                .filter(result -> !result.healthy())
                .map(HealthResult::reason)
                .collect(Collectors.joining("; "));
        return capability + " unavailable. " + detail;
    }

    private String summaryReason(String analysisReason, String fixReason) {
        if (analysisReason == null && fixReason == null) {
            return null;
        }
        if (analysisReason != null && fixReason != null) {
            return analysisReason + " " + fixReason;
        }
        return analysisReason != null ? analysisReason : fixReason;
    }

    private record CachedCapabilities(WorkflowCapabilitiesResponse value, Instant checkedAt) {}
    private record HealthResult(String path, boolean healthy, String reason) {}
}
