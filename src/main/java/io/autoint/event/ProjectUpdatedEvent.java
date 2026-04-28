package io.autoint.event;

import java.util.UUID;

public record ProjectUpdatedEvent(UUID projectId, UUID updatedBy) {
}