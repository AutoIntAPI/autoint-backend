package io.autoint.model.dto.request;

import io.autoint.enums.RepoProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.hibernate.validator.constraints.URL;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConnectRepoRequest {

    @NotNull(message = "provider is required")
    private RepoProvider provider;

    @NotBlank(message = "repositoryUrl is required")
    @URL(message = "repositoryUrl must be a valid URL")
    private String repositoryUrl;

    @NotBlank(message = "accessToken is required")
    private String accessToken;

    // nullable — auto-generated in service if not provided
    private String webhookSecret;

    // nullable — defaults to true in service
    private Boolean autoAnalyze;

    // nullable — defaults to RepoConstants.DEFAULT_BRANCH in service
    private String defaultBranch;
}