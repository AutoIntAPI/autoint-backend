package io.autoint.dto.integration;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record EmailIntegrationRequest(
        @NotNull(message = "enabled is required")
        Boolean enabled,
        @NotEmpty(message = "recipients are required")
        List<@Email(message = "recipient must be a valid email address") String> recipients) {
}
