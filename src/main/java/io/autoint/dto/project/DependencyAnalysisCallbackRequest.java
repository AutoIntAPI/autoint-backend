package io.autoint.dto.project;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;

public record DependencyAnalysisCallbackRequest(
        String status,
        @JsonProperty("analysis_run_id") UUID analysisRunId,
        @JsonProperty("project_id") String projectId,
        JsonNode summary,
        JsonNode result,
        JsonNode error) {}
