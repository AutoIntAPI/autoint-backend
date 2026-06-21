package io.autoint.dto.integration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.hibernate.validator.constraints.URL;

public record SlackIntegrationRequest(
        @NotNull(message = "enabled is required")
        Boolean enabled,
        @NotBlank(message = "webhookUrl is required")
        @URL(message = "webhookUrl must be a valid URL")
        String webhookUrl) {
}
