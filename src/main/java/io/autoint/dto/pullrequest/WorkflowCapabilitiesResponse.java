package io.autoint.dto.pullrequest;

public record WorkflowCapabilitiesResponse(boolean analysisAvailable, boolean fixAvailable, String reason) {}
