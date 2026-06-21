package io.autoint.controller.integration;

import java.net.URI;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.auth.AccessTokenResponse;
import io.autoint.dto.auth.TokenPair;
import io.autoint.security.auth.RefreshTokenCookieService;
import io.autoint.security.oauth.service.GoogleOAuthService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/auth/google")
@RequiredArgsConstructor
public class GoogleOAuthController {

    private final GoogleOAuthService googleOAuthService;
    private final RefreshTokenCookieService refreshTokenCookieService;

    @GetMapping("/start")
    public ResponseEntity<Void> start() {
        String authorizationUrl = googleOAuthService.createAuthorizationUrl();
        return ResponseEntity.status(302).location(URI.create(authorizationUrl)).build();
    }

    @GetMapping("/callback")
    public ResponseEntity<AccessTokenResponse> callback(
            @RequestParam String code,
            @RequestParam String state,
            HttpServletResponse response) {
        TokenPair tokenPair = googleOAuthService.handleCallback(code, state);
        refreshTokenCookieService.writeRefreshTokenCookie(response, tokenPair);
        return ResponseEntity.ok(new AccessTokenResponse(tokenPair.getAccessToken()));
    }
}
