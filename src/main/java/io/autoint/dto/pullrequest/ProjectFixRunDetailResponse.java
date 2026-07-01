package io.autoint.dto.pullrequest;

import com.fasterxml.jackson.databind.JsonNode;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ProjectFixRunDetailResponse {
    private ProjectFixRunMetadataResponse metadata;
    private JsonNode gatewayState;
    private JsonNode gatewayInterrupt;
    private String gatewayStatus;
    private String gatewayFixId;
    private boolean gatewayStateUnavailable;
    private String gatewayError;
}
