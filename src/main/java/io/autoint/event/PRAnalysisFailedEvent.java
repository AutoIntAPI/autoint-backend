package io.autoint.event;

import java.util.UUID;

public record PRAnalysisFailedEvent(UUID analysisRunId, UUID projectId, UUID pullRequestId) {
}
