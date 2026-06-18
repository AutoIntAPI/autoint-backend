package io.autoint.controller;

import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.model.dto.TokenPair;
import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RefreshTokenRequest;
import io.autoint.model.dto.request.ResendVerificationRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.security.auth.AuthService;
import io.autoint.security.auth.RefreshTokenCookieService;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserService userService;
    private final AuthenticatedUserContextService authenticatedUserContextService;
    private final RefreshTokenCookieService refreshTokenCookieService;

    @PostMapping("/register")
    public ResponseEntity<?> registerUser(@Valid @RequestBody RegisterRequest request) {
        // Save the new user to the database and return success response.
        authService.registerUser(request);
        return ResponseEntity.ok(Map.of(
                "message", "User registered successfully"));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest loginRequest, HttpServletResponse response) {
        TokenPair tokenPair = authService.login(loginRequest);
        refreshTokenCookieService.writeRefreshTokenCookie(response, tokenPair);
        return ResponseEntity.ok(new TokenPair(tokenPair.getAccessToken(), null));
    }

    @PostMapping("/refresh-token")
    public ResponseEntity<?> refreshToken(
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse response) {
        String cookieToken = refreshTokenCookieService.extractRefreshToken(servletRequest);
        String fallbackToken = request != null ? request.getRefreshToken() : null;
        TokenPair tokenPair = authService.refreshToken(cookieToken != null ? cookieToken : fallbackToken);
        refreshTokenCookieService.writeRefreshTokenCookie(response, tokenPair);
        return ResponseEntity.ok(new TokenPair(tokenPair.getAccessToken(), null));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletResponse response) {
        refreshTokenCookieService.clearRefreshTokenCookie(response);
        return ResponseEntity.ok("Logged out");
    }

    @GetMapping("/verify-email")
    public ResponseEntity<?> verifyEmail(@RequestParam String token) {
        authService.verifyEmail(token);
        return ResponseEntity.ok("Email verified successfully");
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<?> resendVerification(
            @Valid @RequestBody(required = false) ResendVerificationRequest request) {
        if (request != null && request.getEmail() != null && !request.getEmail().isBlank()) {
            authService.resendVerification(request.getEmail());
        } else {
            UUID userId = authenticatedUserContextService.getCurrentUserId();
            userService.sendVerificationEmail(userId);
        }
        return ResponseEntity.ok("If an unverified account exists for that email, a verification email has been sent.");
    }
}
