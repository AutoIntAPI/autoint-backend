package io.autoint.controller.auth;

import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.auth.AccessTokenResponse;
import io.autoint.dto.auth.LoginRequest;
import io.autoint.dto.auth.ResendVerificationRequest;
import io.autoint.dto.auth.RegisterRequest;
import io.autoint.dto.auth.TokenPair;
import io.autoint.dto.auth.VerifyEmailRequest;
import io.autoint.dto.shared.MessageResponse;
import io.autoint.security.auth.AuthService;
import io.autoint.security.auth.RefreshTokenCookieService;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.user.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserService userService;
    private final AuthenticatedUserContextService authenticatedUserContextService;
    private final RefreshTokenCookieService refreshTokenCookieService;

    @PostMapping("/register")
    public ResponseEntity<MessageResponse> registerUser(@Valid @RequestBody RegisterRequest request) {
        authService.registerUser(request);
        return ResponseEntity.status(201).body(MessageResponse.builder()
                .message("User registered successfully")
                .build());
    }

    @PostMapping("/login")
    public ResponseEntity<AccessTokenResponse> login(
            @Valid @RequestBody LoginRequest loginRequest,
            HttpServletResponse response) {
        TokenPair tokenPair = authService.login(loginRequest);
        refreshTokenCookieService.writeRefreshTokenCookie(response, tokenPair);
        return ResponseEntity.ok(new AccessTokenResponse(tokenPair.getAccessToken()));
    }

    @PostMapping("/refresh-token")
    public ResponseEntity<AccessTokenResponse> refreshToken(
            HttpServletRequest servletRequest,
            HttpServletResponse response) {
        String cookieToken = refreshTokenCookieService.extractRefreshToken(servletRequest);
        TokenPair tokenPair = authService.refreshToken(cookieToken);
        refreshTokenCookieService.writeRefreshTokenCookie(response, tokenPair);
        return ResponseEntity.ok(new AccessTokenResponse(tokenPair.getAccessToken()));
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(HttpServletResponse response) {
        refreshTokenCookieService.clearRefreshTokenCookie(response);
        return ResponseEntity.ok(MessageResponse.builder()
                .message("Logged out")
                .build());
    }

    @PostMapping("/verify-email")
    public ResponseEntity<MessageResponse> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        authService.verifyEmail(request.token());
        return ResponseEntity.ok(MessageResponse.builder()
                .message("Email verified successfully")
                .build());
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<MessageResponse> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request) {
        authService.resendVerification(request.getEmail());
        return ResponseEntity.ok(MessageResponse.builder()
                .message("If an unverified account exists for that email, a verification email has been sent.")
                .build());
    }
}
