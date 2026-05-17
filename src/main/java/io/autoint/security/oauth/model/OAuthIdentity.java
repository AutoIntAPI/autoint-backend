package io.autoint.security.oauth.model;

public record OAuthIdentity(
                String provider,
                String providerUserId,
                String email,
                boolean emailVerified,
                String displayName,
                String avatarUrl) {
}
