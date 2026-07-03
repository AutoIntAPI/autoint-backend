package io.autoint.dto.pullrequest;

public record WorkflowCapabilitiesResponse(
        boolean analysisAvailable,
        boolean fixAvailable,
        String reason,
        String analysisReason,
        String fixReason) {
    public WorkflowCapabilitiesResponse(boolean analysisAvailable, boolean fixAvailable, String reason) {
        this(analysisAvailable, fixAvailable, reason, reason, reason);
    }
}
