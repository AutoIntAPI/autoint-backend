package io.autoint.event;

import io.autoint.enums.OrgRole;
import java.util.UUID;

public record OrgMemberUpdatedEvent(UUID orgId, UUID userId, OrgRole newRole) {
}