package io.autoint.service.repo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import io.autoint.enums.RepoProvider;
import io.autoint.enums.TokenType;
import io.autoint.exception.ForbiddenException;
import io.autoint.security.jwt.JwtService;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RepoConnectionValidationService {

    private static final long VALIDATION_TTL_SECONDS = 10 * 60;

    private final JwtService jwtService;

    public String createToken(
            UUID userId,
            UUID projectId,
            RepoProvider provider,
            String fullName,
            String repositoryUrl,
            String repoName,
            String defaultBranch,
            String accessToken) {

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("tokenType", TokenType.REPO_CONNECTION_VALIDATION.name());
        claims.put("userId", userId.toString());
        claims.put("projectId", projectId.toString());
        claims.put("provider", provider.name());
        claims.put("fullName", fullName);
        claims.put("repositoryUrl", repositoryUrl);
        claims.put("repoName", repoName);
        claims.put("defaultBranch", defaultBranch);
        claims.put("accessTokenHash", hashAccessToken(accessToken));
        claims.put("jti", UUID.randomUUID().toString());

        return jwtService.generateToken("repo-connection-validation", VALIDATION_TTL_SECONDS, claims);
    }

    public ValidatedRepoClaims validateToken(
            String token,
            UUID userId,
            UUID projectId,
            RepoProvider provider,
            String fullName,
            String accessToken) {
        Claims claims = jwtService.extractAllClaims(token);
        if (claims == null
                || !TokenType.REPO_CONNECTION_VALIDATION.name().equals(claims.get("tokenType"))) {
            throw new ForbiddenException("Invalid or expired repository validation token.");
        }

        if (!userId.toString().equals(claims.get("userId", String.class))) {
            throw new ForbiddenException("Repository validation token does not belong to the current user.");
        }
        if (!projectId.toString().equals(claims.get("projectId", String.class))) {
            throw new ForbiddenException("Repository validation token does not belong to this project.");
        }

        String tokenProvider = claims.get("provider", String.class);
        String tokenFullName = claims.get("fullName", String.class);
        String tokenHash = claims.get("accessTokenHash", String.class);
        if (tokenProvider == null
                || !tokenProvider.equals(provider.name())
                || tokenFullName == null
                || !tokenFullName.equals(fullName)
                || tokenHash == null
                || !tokenHash.equals(hashAccessToken(accessToken))) {
            throw new ForbiddenException("Repository validation token does not match the current connection request.");
        }

        return new ValidatedRepoClaims(
                RepoProvider.valueOf(tokenProvider),
                tokenFullName,
                claims.get("repositoryUrl", String.class),
                claims.get("repoName", String.class),
                claims.get("defaultBranch", String.class));
    }

    private String hashAccessToken(String accessToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String normalized = accessToken == null ? "" : accessToken.trim();
            byte[] hashed = digest.digest(normalized.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is not available.", ex);
        }
    }

    public record ValidatedRepoClaims(
            RepoProvider provider,
            String fullName,
            String repositoryUrl,
            String repoName,
            String defaultBranch) {
    }
}
