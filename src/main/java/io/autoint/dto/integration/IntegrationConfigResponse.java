package io.autoint.dto.integration;

import io.autoint.enums.IntegrationScopeType;
import io.autoint.enums.IntegrationType;
import java.util.List;
import java.util.UUID;

public record IntegrationConfigResponse(
        IntegrationType type,
        IntegrationScopeType scopeType,
        UUID scopeId,
        boolean enabled,
        String detail,
        List<String> recipients) {
}
