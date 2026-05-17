package io.autoint.security.oauth;

public record OAuthIdentity(
        String provider,
        String providerUserId,
        String email,
        boolean emailVerified,
        String displayName,
        String avatarUrl) {
}
