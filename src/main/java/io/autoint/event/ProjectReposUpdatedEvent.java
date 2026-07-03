package io.autoint.event;

import java.util.UUID;

public record ProjectReposUpdatedEvent(UUID projectId, UUID userId) {


}
