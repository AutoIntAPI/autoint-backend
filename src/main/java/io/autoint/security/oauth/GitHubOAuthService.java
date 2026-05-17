package io.autoint.security.oauth;

import org.springframework.stereotype.Service;

import io.autoint.model.dto.TokenPair;
import io.autoint.model.dto.response.GitHubOAuthResponse;
import io.autoint.model.entity.User;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GitHubOAuthService {

    private final GitHubOAuthProperties properties;
    private final OAuthStateService oauthStateService;
    private final GitHubOAuthClient gitHubOAuthClient;
    private final OAuthUserResolver oauthUserResolver;
    private final OAuthTokenIssuer oAuthTokenIssuer;
    private final PendingOAuthService pendingOAuthService;

    public String createAuthorizationUrl() {
        String state = oauthStateService.createStateToken();
        return "https://github.com/login/oauth/authorize"
                + "?client_id=" + properties.getClientId()
                + "&redirect_uri=" + properties.getRedirectUri()
                + "&scope=read:user%20user:email"
                + "&state=" + state;
    }

    public GitHubOAuthResponse handleCallback(String code, String state) {
        oauthStateService.validateStateToken(state);

        OAuthIdentity identity = gitHubOAuthClient.fetchIdentityFromCode(code);
        if (identity.email() == null || identity.email().isBlank() || !identity.emailVerified()) {
            String pendingToken = pendingOAuthService.createPendingToken(
                    identity.provider(),
                    identity.providerUserId(),
                    identity.displayName(),
                    identity.avatarUrl());
            return GitHubOAuthResponse.emailRequired(pendingToken);
        }

        User user = oauthUserResolver.resolve(identity);
        TokenPair tokenPair = oAuthTokenIssuer.issue(user);
        return GitHubOAuthResponse.success(tokenPair);
    }

    public GitHubOAuthResponse completeEmail(String pendingToken, String email) {
        OAuthIdentity identity = pendingOAuthService.consumePendingToken(pendingToken, email.trim().toLowerCase());
        User user = oauthUserResolver.resolve(identity);
        TokenPair tokenPair = oAuthTokenIssuer.issue(user);
        return GitHubOAuthResponse.success(tokenPair);
    }
}
