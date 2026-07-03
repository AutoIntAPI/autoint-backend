package io.autoint.security.oauth.client;

import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import io.autoint.config.OutboundHttpClientFactory;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.UnauthorizedException;
import io.autoint.security.oauth.config.GoogleOAuthProperties;
import io.autoint.security.oauth.model.OAuthIdentity;

@Component
public class GoogleOAuthClient implements OAuthClient {

    private static final String GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String GOOGLE_USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo";

    private final WebClient webClient;
    private final GoogleOAuthProperties properties;

    public GoogleOAuthClient(OutboundHttpClientFactory httpClientFactory, GoogleOAuthProperties properties) {
        this.webClient = httpClientFactory.webClientBuilder().build();
        this.properties = properties;
    }

    @Override
    public OAuthIdentity fetchIdentityFromCode(String code) {
        String accessToken = exchangeCodeForToken(code);
        Map<String, Object> userInfo = fetchUserInfo(accessToken);

        String googleId = (String) userInfo.get("sub");
        String email = userInfo.get("email") instanceof String s ? s.trim().toLowerCase() : null;
        boolean emailVerified = Boolean.TRUE.equals(userInfo.get("email_verified"));
        String name = (String) userInfo.get("name");
        String picture = (String) userInfo.get("picture");

        return new OAuthIdentity("google", googleId, email, emailVerified, name, picture);
    }

    private String exchangeCodeForToken(String code) {
        try {
            Map<String, Object> tokenResponse = webClient.post()
                    .uri(GOOGLE_TOKEN_URL)
                    .body(BodyInserters.fromFormData("code", code)
                            .with("client_id", properties.getClientId())
                            .with("client_secret", properties.getClientSecret())
                            .with("redirect_uri", properties.getRedirectUri())
                            .with("grant_type", "authorization_code"))
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            if (tokenResponse == null || tokenResponse.get("access_token") == null) {
                throw new BadRequestException("Failed to exchange Google authorization code.");
            }
            return (String) tokenResponse.get("access_token");
        } catch (WebClientResponseException e) {
            throw new UnauthorizedException("Google token exchange failed.");
        }
    }

    private Map<String, Object> fetchUserInfo(String accessToken) {
        try {
            return webClient.get()
                    .uri(GOOGLE_USERINFO_URL)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();
        } catch (WebClientResponseException e) {
            throw new UnauthorizedException("Failed to fetch user info from Google.");
        }
    }
}
