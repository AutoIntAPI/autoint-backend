package io.autoint.model.dto.internal;

import io.autoint.enums.PullRequestWorkflowAction;
import java.util.List;
import java.util.UUID;

public record InternalPullRequestWorkflowRequest(
        PullRequestWorkflowAction action,
        UUID requestId,
        UUID projectId,
        UUID requestedBy,
        UUID prId,
        UUID pullRequestRepoId,
        Integer pullRequestNumber,
        List<ProjectRepoAccessSnapshot> repos,
        AnalysisCustomizationContext customizationContext) {
}
