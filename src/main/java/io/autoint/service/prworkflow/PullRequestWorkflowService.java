package io.autoint.service.prworkflow;

import io.autoint.enums.PullRequestWorkflowAction;
import io.autoint.model.dto.internal.AnalysisCustomizationContext;
import io.autoint.model.dto.internal.InternalPullRequestWorkflowRequest;
import io.autoint.model.dto.internal.ProjectRepoAccessSnapshot;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.PullRequest;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.ProjectRepoAttachmentRepository;
import io.autoint.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PullRequestWorkflowService {

    private final ProjectRepoAccessSnapshotBuilder snapshotBuilder;
    private final RestInternalPullRequestServiceClient internalPullRequestServiceClient;
    private final ProjectRepoAttachmentRepository projectRepoAttachmentRepository;
    private final ProjectRepository projectRepository;

    public void dispatch(PullRequest pullRequest,
            UUID callerId,
            UUID requestId,
            PullRequestWorkflowAction action) {
        List<ProjectRepoAccessSnapshot> repoSnapshots = snapshotBuilder.buildForPullRequest(pullRequest);
        UUID projectId = projectRepoAttachmentRepository.findProjectIdsByRepoId(pullRequest.getRepo().getId())
                .stream()
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Pull request repository is not attached to any project."));
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
        InternalPullRequestWorkflowRequest request = new InternalPullRequestWorkflowRequest(
                action,
                requestId,
                project.getId(),
                callerId,
                pullRequest.getId(),
                pullRequest.getRepo().getId(),
                pullRequest.getPrNumber(),
                repoSnapshots,
                buildCustomizationContext(project));

        internalPullRequestServiceClient.dispatch(request);
    }

    private AnalysisCustomizationContext buildCustomizationContext(Project project) {
        return new AnalysisCustomizationContext(
                project.getAnalysisInstructions(),
                project.getPreferredReviewStyle(),
                project.isIncludeSecurityReview());
    }
}
