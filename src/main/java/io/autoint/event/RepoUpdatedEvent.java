package io.autoint.event;

import java.util.UUID;

public record RepoUpdatedEvent(UUID repoId, UUID orgId, UUID updatedBy) {
}