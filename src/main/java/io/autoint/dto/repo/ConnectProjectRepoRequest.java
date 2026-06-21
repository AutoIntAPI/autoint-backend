package io.autoint.dto.repo;

import io.autoint.enums.RepoProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.hibernate.validator.constraints.URL;

public record ConnectProjectRepoRequest(
        @NotNull(message = "provider is required")
        RepoProvider provider,
        @NotBlank(message = "repositoryUrl is required")
        @URL(message = "repositoryUrl must be a valid URL")
        String repositoryUrl,
        @NotBlank(message = "accessToken is required")
        String accessToken,
        String validationToken,
        String webhookSecret,
        Boolean autoAnalyze,
        String defaultBranch) {
}
