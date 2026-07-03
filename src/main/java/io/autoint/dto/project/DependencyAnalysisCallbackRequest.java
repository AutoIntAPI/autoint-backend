package io.autoint.dto.project;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;

public record DependencyAnalysisCallbackRequest(
        String status,
        @JsonProperty("analysis_id") UUID analysisRunId,
        @JsonProperty("project_id") String projectId,
        @JsonProperty("progress_percentage") Integer progressPercentage,
        Integer progress,
        JsonNode summary,
        JsonNode result,
        JsonNode error) {}
