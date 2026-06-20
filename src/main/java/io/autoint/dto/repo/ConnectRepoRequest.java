package io.autoint.dto.repo;

import java.util.UUID;

import org.hibernate.validator.constraints.URL;

import io.autoint.enums.RepoProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConnectRepoRequest {

    @NotNull(message = "projectId is required")
    private UUID projectId;

    @NotNull(message = "provider is required")
    private RepoProvider provider;

    @NotBlank(message = "repositoryUrl is required")
    @URL(message = "repositoryUrl must be a valid URL")
    private String repositoryUrl;

    @NotBlank(message = "accessToken is required")
    private String accessToken;

    // returned by the validate endpoint and reused by connect to avoid
    // hitting GitHub twice for the same repo verification
    private String validationToken;

    // nullable — auto-generated in service if not provided
    private String webhookSecret;

    // nullable — defaults to true in service
    private Boolean autoAnalyze;

    private String defaultBranch;
}
