package io.autoint.event;

import java.util.UUID;

public record ProjectMemberChangedEvent(UUID projectId, UUID userId, ChangeType changeType) {

    public enum ChangeType {
        ADDED,
        UPDATED,
        REMOVED
    }
}