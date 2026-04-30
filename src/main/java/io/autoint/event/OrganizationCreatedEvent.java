package io.autoint.event;

import java.util.UUID;

public record OrganizationCreatedEvent(UUID orgId, String orgName, UUID createdBy) {
}