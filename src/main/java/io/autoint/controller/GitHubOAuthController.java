package io.autoint.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.model.dto.request.CompleteGitHubEmailRequest;
import io.autoint.model.dto.response.GitHubOAuthResponse;
import io.autoint.security.oauth.GitHubOAuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth/github")
@RequiredArgsConstructor
public class GitHubOAuthController {

    private final GitHubOAuthService gitHubOAuthService;

    @GetMapping("/start")
    public ResponseEntity<Void> start() {
        String authorizationUrl = gitHubOAuthService.createAuthorizationUrl();
        return ResponseEntity.status(302).location(URI.create(authorizationUrl)).build();
    }

    @GetMapping("/callback")
    public ResponseEntity<GitHubOAuthResponse> callback(
            @RequestParam String code,
            @RequestParam String state) {
        return ResponseEntity.ok(gitHubOAuthService.handleCallback(code, state));
    }

    @PostMapping("/complete-email")
    public ResponseEntity<GitHubOAuthResponse> completeEmail(@Valid @RequestBody CompleteGitHubEmailRequest request) {
        return ResponseEntity.ok(gitHubOAuthService.completeEmail(request.getPendingOAuthToken(), request.getEmail()));
    }
}
