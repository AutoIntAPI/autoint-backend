package io.autoint.event;

import java.util.UUID;

public record OrgMemberRemovedEvent(UUID orgId, UUID userId) {
}