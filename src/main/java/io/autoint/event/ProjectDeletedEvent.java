package io.autoint.event;

import java.util.UUID;

public record ProjectDeletedEvent(UUID projectId, UUID repoId, UUID orgId, UUID deletedBy, String reason) {
}