package io.autoint.controller.support;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import io.autoint.security.auth.CustomUserDetails;
import io.autoint.security.jwt.JwtService;

public final class SecurityTestUtils {

    private SecurityTestUtils() {
    }

    public static RequestPostProcessor bearerToken(String token) {
        return request -> {
            request.addHeader("Authorization", "Bearer " + token);
            return request;
        };
    }

    public static String stubJwtAuthentication(JwtService jwtService,
                                               UserDetailsService userDetailsService,
                                               UUID userId,
                                               String username,
                                               String... roles) {
        String token = "test-token-" + userId;
        CustomUserDetails userDetails = buildUserDetails(userId, username, roles);

        given(jwtService.isValidToken(token)).willReturn(true);
        given(jwtService.isAccessToken(token)).willReturn(true);
        given(jwtService.extractUsernameFromToken(token)).willReturn(username);
        given(userDetailsService.loadUserByUsername(username)).willReturn(userDetails);
        given(jwtService.validateTokenForUser(eq(token), any(UserDetails.class))).willReturn(true);

        return token;
    }

    private static CustomUserDetails buildUserDetails(UUID userId, String username, String... roles) {
        List<GrantedAuthority> authorities = Arrays.stream(roles)
            .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
            .collect(Collectors.toList());
        return new CustomUserDetails(userId, username, "password", authorities);
    }
}
