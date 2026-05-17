package io.autoint.security.oauth.service;

import org.springframework.stereotype.Service;

import io.autoint.model.dto.TokenPair;
import io.autoint.model.dto.response.GitHubOAuthResponse;
import io.autoint.model.entity.User;
import io.autoint.security.oauth.client.OAuthClient;
import io.autoint.security.oauth.config.GitHubOAuthProperties;
import io.autoint.security.oauth.model.OAuthIdentity;
import io.autoint.security.oauth.resolver.GitHubOAuthUserResolver;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GitHubOAuthService {

    private final GitHubOAuthProperties properties;
    private final OAuthStateService oauthStateService;
    private final OAuthClient gitHubOAuthClient;
    private final GitHubOAuthUserResolver oauthUserResolver;
    private final OAuthTokenIssuer oAuthTokenIssuer;

    public String createAuthorizationUrl() {
        String state = oauthStateService.createStateToken("github");
        return "https://github.com/login/oauth/authorize"
                + "?client_id=" + properties.getClientId()
                + "&redirect_uri=" + properties.getRedirectUri()
                + "&scope=read:user%20user:email"
                + "&state=" + state;
    }

    public GitHubOAuthResponse handleCallback(String code, String state) {
        oauthStateService.validateStateToken(state, "github");

        OAuthIdentity identity = gitHubOAuthClient.fetchIdentityFromCode(code);
        User user = oauthUserResolver.resolve(identity);
        TokenPair tokenPair = oAuthTokenIssuer.issue(user);
        return GitHubOAuthResponse.success(tokenPair);
    }
}
