package io.autoint.security.oauth;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import io.autoint.enums.TokenType;
import io.autoint.exception.ForbiddenException;
import io.autoint.security.jwt.JwtService;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PendingOAuthService {

    private static final long PENDING_TTL_SECONDS = 10 * 60;

    private final JwtService jwtService;
    private final Set<String> consumedJti = ConcurrentHashMap.newKeySet();

    public String createPendingToken(String provider, String providerUserId, String displayName, String avatarUrl) {
        String jti = UUID.randomUUID().toString();
        Map<String, Object> claims = Map.of(
                "tokenType", TokenType.GITHUB_OAUTH_PENDING.name(),
                "provider", provider,
                "providerUserId", providerUserId,
                "displayName", displayName == null ? "" : displayName,
                "avatarUrl", avatarUrl == null ? "" : avatarUrl,
                "jti", jti);
        return jwtService.generateToken("pending-oauth", PENDING_TTL_SECONDS, claims);
    }

    public OAuthIdentity consumePendingToken(String token, String email) {
        Claims claims = jwtService.extractAllClaims(token);
        if (claims == null || !TokenType.GITHUB_OAUTH_PENDING.name().equals(claims.get("tokenType"))) {
            throw new ForbiddenException("Invalid or expired pending OAuth token.");
        }

        String jti = claims.get("jti", String.class);
        if (jti == null || !consumedJti.add(jti)) {
            throw new ForbiddenException("Pending OAuth token already used.");
        }

        String provider = claims.get("provider", String.class);
        String providerUserId = claims.get("providerUserId", String.class);
        String displayName = claims.get("displayName", String.class);
        String avatarUrl = claims.get("avatarUrl", String.class);

        return new OAuthIdentity(provider, providerUserId, email, true, blankToNull(displayName), blankToNull(avatarUrl));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
