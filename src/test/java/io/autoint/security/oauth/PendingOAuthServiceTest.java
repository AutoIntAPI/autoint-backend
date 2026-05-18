package io.autoint.security.oauth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.autoint.exception.ForbiddenException;
import io.autoint.security.jwt.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PendingOAuthServiceTest {

    private PendingOAuthService pendingOAuthService;

    @BeforeEach
    void setUp() {
        JwtService jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "jwtSecret", "ZCDDa/o3qyLL7jS6n1+UpKIaWqihZulfPhbuB+vy07c=");
        pendingOAuthService = new PendingOAuthService(jwtService);
    }

    @Test
    void consumePendingToken_firstUseSucceeds_secondUseFails() {
        String token = pendingOAuthService.createPendingToken("github", "123", "John", "https://avatar");

        OAuthIdentity identity = pendingOAuthService.consumePendingToken(token, "john@test.com");
        assertEquals("john@test.com", identity.email());
        assertEquals("123", identity.providerUserId());

        assertThrows(ForbiddenException.class, () -> pendingOAuthService.consumePendingToken(token, "john@test.com"));
    }
}
