package io.autoint.model.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CompleteGitHubEmailRequest {

    @NotBlank(message = "Pending OAuth token is required")
    private String pendingOAuthToken;

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be valid")
    private String email;
}
