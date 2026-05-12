package io.autoint.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.model.dto.TokenPair;
import io.autoint.security.google.GoogleCallbackRequest;
import io.autoint.security.google.GoogleOAuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth/google")
@RequiredArgsConstructor
public class GoogleOAuthController {

    private final GoogleOAuthService googleOAuthService;

    @PostMapping("/callback")
    public ResponseEntity<TokenPair> callback(@Valid @RequestBody GoogleCallbackRequest request) {
        TokenPair tokenPair = googleOAuthService.handleCallback(request.getCode());
        return ResponseEntity.ok(tokenPair);
    }
}
