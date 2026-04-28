package io.autoint.event;

import java.util.UUID;

public record RepoDeletedEvent(UUID repoId, UUID orgId, UUID deletedBy) {
}