package io.autoint.model.dto.internal;

import java.time.Instant;
import java.util.UUID;

public record ProjectRepoAccessSnapshot(
                UUID repoId,
                String provider,
                String fullName,
                String defaultBranch,
                String repositoryUrl,
                String accessToken,
                Instant tokenExpiresAt) {
}
