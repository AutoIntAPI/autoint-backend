package io.autoint.event;

import java.util.UUID;

public record ProjectMembershipChangedEvent(UUID projectId, UUID userId, ChangeType changeType) {

    public enum ChangeType {
        ADDED,
        UPDATED,
        REMOVED
    }
}