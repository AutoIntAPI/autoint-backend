package io.autoint.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.model.dto.TokenPair;
import io.autoint.security.oauth.service.GoogleOAuthService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth/google")
@RequiredArgsConstructor
public class GoogleOAuthController {

    private final GoogleOAuthService googleOAuthService;

    @GetMapping("/start")
    public ResponseEntity<Void> start() {
        String authorizationUrl = googleOAuthService.createAuthorizationUrl();
        return ResponseEntity.status(302).location(URI.create(authorizationUrl)).build();
    }

    @GetMapping("/callback")
    public ResponseEntity<TokenPair> callback(
            @RequestParam String code,
            @RequestParam String state) {
        TokenPair tokenPair = googleOAuthService.handleCallback(code, state);
        return ResponseEntity.ok(tokenPair);
    }
}
