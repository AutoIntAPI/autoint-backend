package io.autoint.security.oauth.client;

import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import io.autoint.config.OutboundHttpClientFactory;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.UnauthorizedException;
import io.autoint.security.oauth.config.GitHubOAuthProperties;
import io.autoint.security.oauth.model.OAuthIdentity;

@Component
public class GitHubOAuthClient implements OAuthClient {

    private static final String TOKEN_URL = "https://github.com/login/oauth/access_token";
    private static final String USER_URL = "https://api.github.com/user";
    private static final String EMAILS_URL = "https://api.github.com/user/emails";

    private final WebClient webClient;
    private final GitHubOAuthProperties properties;

    public GitHubOAuthClient(OutboundHttpClientFactory httpClientFactory, GitHubOAuthProperties properties) {
        this.webClient = httpClientFactory.webClientBuilder().build();
        this.properties = properties;
    }

    @Override
    public OAuthIdentity fetchIdentityFromCode(String code) {
        String accessToken = exchangeCodeForAccessToken(code);
        Map<String, Object> user = fetchUser(accessToken);

        String githubId = String.valueOf(user.get("id"));
        String login = (String) user.get("login");
        String avatarUrl = (String) user.get("avatar_url");
        String name = user.get("name") != null ? (String) user.get("name") : login;

        EmailResolution emailResolution = resolveEmail(accessToken);
        if (emailResolution.email() == null || emailResolution.email().isBlank() || !emailResolution.verified()) {
            throw new UnauthorizedException("GitHub account must have a verified email to complete sign-in.");
        }

        return new OAuthIdentity("github", githubId, emailResolution.email(), emailResolution.verified(), name,
                avatarUrl);
    }

    private String exchangeCodeForAccessToken(String code) {
        try {
            Map<String, Object> response = webClient.post()
                    .uri(TOKEN_URL)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(BodyInserters.fromFormData("client_id", properties.getClientId())
                            .with("client_secret", properties.getClientSecret())
                            .with("code", code)
                            .with("redirect_uri", properties.getRedirectUri()))
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            if (response == null || response.get("access_token") == null) {
                throw new BadRequestException("Failed to exchange GitHub authorization code.");
            }

            return (String) response.get("access_token");
        } catch (WebClientResponseException ex) {
            throw new UnauthorizedException("GitHub token exchange failed.");
        }
    }

    private Map<String, Object> fetchUser(String accessToken) {
        try {
            return webClient.get()
                    .uri(USER_URL)
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Accept", "application/vnd.github+json")
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();
        } catch (WebClientResponseException ex) {
            throw new UnauthorizedException("Failed to fetch GitHub user info.");
        }
    }

    private EmailResolution resolveEmail(String accessToken) {
        try {
            List<Map<String, Object>> emails = webClient.get()
                    .uri(EMAILS_URL)
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Accept", "application/vnd.github+json")
                    .retrieve()
                    .bodyToMono(List.class)
                    .block();

            if (emails == null || emails.isEmpty()) {
                throw new UnauthorizedException("No email found for GitHub account.");
            }

            Map<String, Object> selected = emails.stream()
                    .filter(e -> Boolean.TRUE.equals(e.get("primary")))
                    .findFirst()
                    .orElse(emails.get(0));

            String email = (String) selected.get("email");
            boolean verified = Boolean.TRUE.equals(selected.get("verified"));
            if (email == null || email.isBlank()) {
                throw new UnauthorizedException("GitHub email payload is missing email address.");
            }
            return new EmailResolution(email, verified);
        } catch (WebClientResponseException ex) {
            throw new UnauthorizedException("Failed to fetch GitHub user email.");
        }
    }

    private record EmailResolution(String email, boolean verified) {
    }
}
