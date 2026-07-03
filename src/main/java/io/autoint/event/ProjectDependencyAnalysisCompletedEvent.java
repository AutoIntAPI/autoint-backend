package io.autoint.event;

import java.util.UUID;

public record ProjectDependencyAnalysisCompletedEvent(UUID analysisRunId, UUID projectId) {
}
