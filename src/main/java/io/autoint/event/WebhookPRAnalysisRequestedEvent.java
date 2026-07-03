package io.autoint.event;

import java.util.UUID;

public record WebhookPRAnalysisRequestedEvent(UUID repoId, UUID pullRequestId) {
}
