package io.autoint.security.oauth;

import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import io.autoint.enums.TokenType;
import io.autoint.exception.ForbiddenException;
import io.autoint.security.jwt.JwtService;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OAuthStateService {

    private static final long STATE_TTL_SECONDS = 10 * 60;

    private final JwtService jwtService;

    public String createStateToken() {
        Map<String, Object> claims = Map.of(
                "tokenType", TokenType.GITHUB_OAUTH_STATE.name(),
                "jti", UUID.randomUUID().toString());
        return jwtService.generateToken("github-oauth", STATE_TTL_SECONDS, claims);
    }

    public void validateStateToken(String token) {
        Claims claims = jwtService.extractAllClaims(token);
        if (claims == null || !TokenType.GITHUB_OAUTH_STATE.name().equals(claims.get("tokenType"))) {
            throw new ForbiddenException("Invalid or expired OAuth state.");
        }
    }
}
