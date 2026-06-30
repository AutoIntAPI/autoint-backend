package io.autoint.dto.pullrequest;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

public record FixCallbackRequest(
        String status,
        @JsonProperty("fix_id") String fixId,
        JsonNode interrupt,
        JsonNode state,
        JsonNode error) {}
