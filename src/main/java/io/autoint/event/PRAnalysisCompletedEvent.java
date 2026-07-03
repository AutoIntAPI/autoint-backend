package io.autoint.event;

import java.util.UUID;

public record PRAnalysisCompletedEvent(UUID analysisRunId, UUID projectId, UUID pullRequestId) {
}
