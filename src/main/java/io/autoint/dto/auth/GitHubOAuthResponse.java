package io.autoint.dto.auth;

import io.autoint.dto.auth.TokenPair;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class GitHubOAuthResponse {

    private String status;
    private TokenPair tokenPair;
    private String message;

    public static GitHubOAuthResponse success(TokenPair tokenPair) {
        return GitHubOAuthResponse.builder()
                .status("SUCCESS")
                .tokenPair(tokenPair)
                .message("GitHub sign-in completed.")
                .build();
    }
}
