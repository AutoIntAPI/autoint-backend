package io.autoint.security.oauth;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.autoint.exception.ForbiddenException;
import io.autoint.security.jwt.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class OAuthStateServiceTest {

    private OAuthStateService stateService;

    @BeforeEach
    void setUp() {
        JwtService jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "jwtSecret", "ZCDDa/o3qyLL7jS6n1+UpKIaWqihZulfPhbuB+vy07c=");
        stateService = new OAuthStateService(jwtService);
    }

    @Test
    void validateStateToken_validToken_passes() {
        String token = stateService.createStateToken();
        assertDoesNotThrow(() -> stateService.validateStateToken(token));
    }

    @Test
    void validateStateToken_invalidToken_throwsForbidden() {
        assertThrows(ForbiddenException.class, () -> stateService.validateStateToken("bad-token"));
    }
}
