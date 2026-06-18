package io.autoint.controller.integration;

import java.net.URI;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.auth.GitHubOAuthResponse;
import io.autoint.security.auth.RefreshTokenCookieService;
import io.autoint.security.oauth.service.GitHubOAuthService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth/github")
@RequiredArgsConstructor
public class GitHubOAuthController {

    private final GitHubOAuthService gitHubOAuthService;
    private final RefreshTokenCookieService refreshTokenCookieService;

    @GetMapping("/start")
    public ResponseEntity<Void> start() {
        String authorizationUrl = gitHubOAuthService.createAuthorizationUrl();
        return ResponseEntity.status(302).location(URI.create(authorizationUrl)).build();
    }

    @GetMapping("/callback")
    public ResponseEntity<GitHubOAuthResponse> callback(
            @RequestParam String code,
            @RequestParam String state,
            HttpServletResponse response) {
        GitHubOAuthResponse oauthResponse = gitHubOAuthService.handleCallback(code, state);
        refreshTokenCookieService.writeRefreshTokenCookie(response, oauthResponse.getTokenPair());
        return ResponseEntity.ok(
                GitHubOAuthResponse.success(
                        new io.autoint.dto.auth.TokenPair(
                                oauthResponse.getTokenPair().getAccessToken(),
                                null)));
    }
}
