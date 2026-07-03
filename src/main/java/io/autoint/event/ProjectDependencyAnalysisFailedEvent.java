package io.autoint.event;

import java.util.UUID;

public record ProjectDependencyAnalysisFailedEvent(UUID analysisRunId, UUID projectId) {
}
