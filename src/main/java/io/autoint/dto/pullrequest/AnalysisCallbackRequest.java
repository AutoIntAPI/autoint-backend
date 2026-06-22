package io.autoint.dto.pullrequest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.annotation.JsonProperty;

public record AnalysisCallbackRequest(String status, @JsonProperty("task_id") String taskId,
        JsonNode report, JsonNode error) {}
