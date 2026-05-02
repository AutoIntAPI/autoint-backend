package io.autoint.event;

import java.util.UUID;

public record OrganizationUpdatedEvent(UUID orgId, UUID updatedBy) {
}