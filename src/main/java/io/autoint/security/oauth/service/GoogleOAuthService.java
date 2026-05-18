package io.autoint.security.oauth.service;

import io.autoint.model.dto.TokenPair;
import io.autoint.model.entity.User;
import io.autoint.security.oauth.client.GoogleOAuthClient;
import io.autoint.security.oauth.config.GoogleOAuthProperties;
import io.autoint.security.oauth.model.OAuthIdentity;
import io.autoint.security.oauth.resolver.GoogleOAuthUserResolver;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;

@Service
public class GoogleOAuthService {

    private final GoogleOAuthProperties properties;
    private final OAuthStateService oauthStateService;
    private final GoogleOAuthClient googleOAuthClient;
    private final GoogleOAuthUserResolver userResolver;
    private final OAuthTokenIssuer tokenIssuer;

    public GoogleOAuthService(
            GoogleOAuthProperties properties,
            OAuthStateService oauthStateService,
            GoogleOAuthClient googleOAuthClient,
            GoogleOAuthUserResolver userResolver,
            OAuthTokenIssuer tokenIssuer) {
        this.properties = properties;
        this.oauthStateService = oauthStateService;
        this.googleOAuthClient = googleOAuthClient;
        this.userResolver = userResolver;
        this.tokenIssuer = tokenIssuer;
    }

    public String createAuthorizationUrl() {
        String state = oauthStateService.createStateToken("google");
        return "https://accounts.google.com/o/oauth2/v2/auth"
                + "?client_id=" + encode(properties.getClientId())
                + "&redirect_uri=" + encode(properties.getRedirectUri())
                + "&response_type=code"
                + "&scope=" + encode("openid email profile")
                + "&access_type=offline"
                + "&prompt=consent"
                + "&state=" + encode(state);
    }

    public TokenPair handleCallback(String code, String state) {
        oauthStateService.validateStateToken(state, "google");
        OAuthIdentity identity = googleOAuthClient.fetchIdentityFromCode(code);
        User user = userResolver.resolve(identity);
        return tokenIssuer.issue(user);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
