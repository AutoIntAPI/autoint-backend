package io.autoint.event;

import java.util.UUID;

public record OrgMembershipRemovedEvent(UUID orgId, UUID userId) {
}