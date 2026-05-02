package io.autoint.event;

import java.util.UUID;

public record ProjectCreatedEvent(UUID projectId, UUID repoId, UUID orgId, UUID createdBy) {
}