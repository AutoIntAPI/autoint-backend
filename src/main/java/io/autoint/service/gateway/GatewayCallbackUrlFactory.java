package io.autoint.service.gateway;

import io.autoint.config.GatewayProperties;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GatewayCallbackUrlFactory {
    private final GatewayProperties properties;

    public String pullRequestAnalysis(UUID runId) {
        return build("/api/v1/internal/pull-request-analyses/" + runId + "/callback");
    }

    public String dependencyAnalysis(UUID analysisRunId) {
        return build("/api/v1/internal/dependency-analyses/" + analysisRunId + "/callback");
    }

    public String fixRun(UUID fixRunId) {
        return build("/api/v1/internal/fix-runs/" + fixRunId + "/callback");
    }

    private String build(String path) {
        String baseUrl = properties.getCallbackBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("Gateway callback base URL is not configured.");
        }
        String normalizedBase = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return normalizedBase + path;
    }
}
