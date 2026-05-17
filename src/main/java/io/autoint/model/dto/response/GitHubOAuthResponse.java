package io.autoint.model.dto.response;

import io.autoint.model.dto.TokenPair;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class GitHubOAuthResponse {

    private String status;
    private TokenPair tokenPair;
    private String pendingOAuthToken;
    private String message;

    public static GitHubOAuthResponse success(TokenPair tokenPair) {
        return GitHubOAuthResponse.builder()
                .status("SUCCESS")
                .tokenPair(tokenPair)
                .message("GitHub sign-in completed.")
                .build();
    }

    public static GitHubOAuthResponse emailRequired(String pendingToken) {
        return GitHubOAuthResponse.builder()
                .status("EMAIL_REQUIRED")
                .pendingOAuthToken(pendingToken)
                .message("Verified email is required to complete sign-in.")
                .build();
    }
}
