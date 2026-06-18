package io.autoint.security.auth;

import java.util.Set;
import java.util.UUID;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import io.autoint.enums.UserRoleName;
import io.autoint.exception.ForbiddenException;
import io.autoint.exception.NotFoundException;
import io.autoint.model.dto.TokenPair;
import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RefreshTokenRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.model.entity.User;
import io.autoint.repository.UserRepository;
import io.autoint.security.jwt.JwtService;
import io.autoint.service.OrganizationService;
import io.autoint.service.UserService;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

@Service
@Validated
@AllArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
    private final UserService userService;
    private final OrganizationService organizationService;

    @Transactional
    public void registerUser(RegisterRequest registerRequest) {
        String normalizedEmail = registerRequest.getEmail().trim().toLowerCase();

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("Email is already in use");
        }

        User user = User.builder()
                .email(normalizedEmail)
                .password(passwordEncoder.encode(registerRequest.getPassword()))
                .roles(Set.of(UserRoleName.USER))
                .build();


        User saved = userRepository.save(user);

        userService.sendVerificationEmail(saved.getId());
    }

    public TokenPair login(LoginRequest loginRequest) {
        String normalizedEmail = loginRequest.getEmail().trim().toLowerCase();

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        normalizedEmail,
                        loginRequest.getPassword()
                )
        );

        SecurityContextHolder.getContext().setAuthentication(authentication);

        TokenPair tokenPair = jwtService.generateTokenPair(authentication);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new NotFoundException("User not found: " + normalizedEmail));
        organizationService.ensurePersonalOrganization(user);
        return tokenPair;
    }

    @Transactional
    public void verifyEmail(String token) {
        if (!jwtService.isEmailVerificationToken(token)) {
            throw new ForbiddenException("Invalid or malformed email verification token.");
        }
        UUID userId = jwtService.extractUserIdFromEmailVerificationToken(token);
        String email = jwtService.extractUsernameFromToken(token);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found."));

        if (!email.equalsIgnoreCase(user.getEmail())) {
            throw new ForbiddenException("Verification token does not match the current email address.");
        }

        user.setEmailVerified(true);
        userRepository.save(user);
        organizationService.ensurePersonalOrganization(user);
    }

    public TokenPair refreshToken(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new IllegalArgumentException("Missing refresh token");
        }

        if (!jwtService.isRefreshToken(refreshToken)) {
            throw new IllegalArgumentException("Invalid refresh token");
        }

        String email = jwtService.extractUsernameFromToken(refreshToken);
        UserDetails userDetails = userDetailsService.loadUserByUsername(email);

        if (userDetails == null) {
            throw new IllegalArgumentException("User not found");
        }

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        userDetails,
                        null,
                        userDetails.getAuthorities()
                );

        String accessToken = jwtService.generateAccessToken(authentication);
        return new TokenPair(accessToken, refreshToken);
    }

    public TokenPair refreshToken(@Valid RefreshTokenRequest request) {
        return refreshToken(request != null ? request.getRefreshToken() : null);
    }

    public void resendVerification(String email) {
        if (email == null || email.isBlank()) {
            return;
        }

        String normalizedEmail = email.trim().toLowerCase();
        userRepository.findByEmail(normalizedEmail)
                .filter(user -> !user.isEmailVerified())
                .ifPresent(user -> userService.sendVerificationEmail(user.getId()));
    }
}
