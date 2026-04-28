package io.autoint.event;

import java.util.UUID;

public record OrganizationDeletedEvent(UUID orgId, String orgName, UUID deletedBy, String reason) {
}