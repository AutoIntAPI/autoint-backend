package io.autoint.service.notification;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.autoint.entity.Project;
import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.entity.ProjectMember;
import io.autoint.entity.PullRequest;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.enums.NotificationCategory;
import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.Severity;
import io.autoint.event.PRAnalysisCompletedEvent;
import io.autoint.event.PRAnalysisFailedEvent;
import io.autoint.event.PRAnalysisQueuedEvent;
import io.autoint.event.PRApprovedEvent;
import io.autoint.event.PRBlockedEvent;
import io.autoint.event.ProjectDependencyAnalysisCompletedEvent;
import io.autoint.event.ProjectDependencyAnalysisFailedEvent;
import io.autoint.event.ProjectMemberChangedEvent;
import io.autoint.repository.project.ProjectDependencyAnalysisRunRepository;
import io.autoint.repository.project.ProjectMemberRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.pullrequest.PullRequestAnalysisRunRepository;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sends user-facing email notifications for important PR and project lifecycle
 * events through {@link NotificationService}, so user email preferences remain
 * the single delivery gate.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private static final ZoneId EMAIL_ZONE = ZoneId.systemDefault();
    private static final DateTimeFormatter EMAIL_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final NotificationService notificationService;
    private final PullRequestRepository pullRequestRepository;
    private final PullRequestAnalysisRunRepository analysisRunRepository;
    private final ProjectDependencyAnalysisRunRepository dependencyAnalysisRunRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectRepoAttachmentRepository projectRepoAttachmentRepository;
    private final UserRepository userRepository;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPRApproved(PRApprovedEvent event) {
        PullRequest pr = findPR(event.getPrId());
        if (pr == null) {
            return;
        }

        String contextTitle = prTitle(pr);
        String approverName = resolveDisplayName(event.getApprovedBy());
        String subject = "PR approved - " + contextTitle;
        String body = contextTitle + " was approved in " + pr.getRepo().getFullName() + ".\n\n"
                + "Approved by: " + approverName + "\n"
                + "Branches: " + branchLine(pr) + "\n"
                + "Project: " + projectNamesForRepo(event.getRepoId());

        for (UUID memberId : repoAudienceIds(event.getRepoId(), event.getApprovedBy())) {
            notificationService.sendNotification(memberId, NotificationCategory.GENERAL, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPRBlocked(PRBlockedEvent event) {
        PullRequest pr = findPR(event.getPrId());
        if (pr == null) {
            return;
        }

        String contextTitle = prTitle(pr);
        String blockerName = resolveDisplayName(event.getBlockedBy());
        String subject = "PR blocked - " + contextTitle;
        String body = contextTitle + " was blocked in " + pr.getRepo().getFullName() + ".\n\n"
                + "Blocked by: " + blockerName + "\n"
                + "Reason: " + valueOrDefault(event.getReason(), "No reason provided") + "\n"
                + "Branches: " + branchLine(pr) + "\n\n"
                + "This notification respects your breaking-change alert preference.";

        for (UUID memberId : repoAudienceIds(event.getRepoId(), event.getBlockedBy())) {
            notificationService.sendNotification(memberId, NotificationCategory.BREAKING_CHANGE, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPRAnalysisQueued(PRAnalysisQueuedEvent event) {
        PullRequest pr = findPR(event.getPrId());
        if (pr == null) {
            return;
        }

        String contextTitle = prTitle(pr);
        String subject = "Analysis started - " + contextTitle;
        String body = "Analysis has started for " + contextTitle + " in " + pr.getRepo().getFullName() + ".\n\n"
                + "Project: " + projectNamesForRepo(event.getRepoId()) + "\n"
                + "Repository: " + pr.getRepo().getFullName() + "\n"
                + "Branches: " + branchLine(pr) + "\n"
                + "Run ID: " + event.getAnalysisJobId() + "\n\n"
                + "We will email you again when the analysis result is ready.";

        for (UUID memberId : repoAudienceIds(event.getRepoId(), null)) {
            notificationService.sendNotification(memberId, NotificationCategory.GENERAL, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPRAnalysisCompleted(PRAnalysisCompletedEvent event) {
        PullRequestAnalysisRun run = findAnalysisRun(event.analysisRunId());
        if (run == null) {
            return;
        }

        PullRequest pr = run.getPullRequest();
        String contextTitle = prTitle(pr);
        String subject = "Analysis completed - " + contextTitle;
        String body = "Analysis completed for " + contextTitle + " in " + pr.getRepo().getFullName() + ".\n\n"
                + "Project: " + run.getProject().getName() + "\n"
                + "Status: Completed\n"
                + "Affected services: " + valueOrDefault(run.getTotalAffectedServices(), 0) + "\n"
                + "Estimated blast radius: " + valueOrDefault(run.getEstimatedBlastRadius(), "Not available") + "\n"
                + "Confidence: " + formatConfidence(run.getConfidence()) + "\n\n"
                + "Summary:\n" + valueOrDefault(run.getSummary(), "No summary was returned.") + "\n\n"
                + "Suggested actions:\n" + formatSuggestedActions(run);

        NotificationCategory category = run.getEstimatedBlastRadius() == Severity.HIGH
                ? NotificationCategory.BREAKING_CHANGE
                : NotificationCategory.GENERAL;
        for (UUID memberId : repoAudienceIds(pr.getRepo().getId(), null)) {
            notificationService.sendNotification(memberId, category, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPRAnalysisFailed(PRAnalysisFailedEvent event) {
        PullRequestAnalysisRun run = findAnalysisRun(event.analysisRunId());
        if (run == null) {
            return;
        }

        PullRequest pr = run.getPullRequest();
        String contextTitle = prTitle(pr);
        String subject = "Analysis failed - " + contextTitle;
        String body = "Analysis could not be completed for " + contextTitle + " in "
                + pr.getRepo().getFullName() + ".\n\n"
                + "Project: " + run.getProject().getName() + "\n"
                + "Status: Failed\n"
                + "Error code: " + valueOrDefault(run.getErrorCode(), "ANALYSIS_FAILED") + "\n\n"
                + "Reason:\n" + valueOrDefault(run.getErrorMessage(), "Analysis failed.") + "\n\n"
                + "You can retry the analysis from AutoInt after checking the repository connection.";

        for (UUID memberId : repoAudienceIds(pr.getRepo().getId(), null)) {
            notificationService.sendNotification(memberId, NotificationCategory.GENERAL, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDependencyAnalysisCompleted(ProjectDependencyAnalysisCompletedEvent event) {
        ProjectDependencyAnalysisRun run = findDependencyRun(event.analysisRunId());
        if (run == null) {
            return;
        }

        Project project = run.getProject();
        String contextTitle = project.getName() + " dependency graph";
        String subject = "Dependency graph completed - " + project.getName();
        String body = "The dependency graph analysis completed for " + project.getName() + ".\n\n"
                + "Project: " + project.getName() + "\n"
                + "Repositories scanned: " + valueOrDefault(run.getRepoCount(), 0) + "\n"
                + "Status: Completed\n"
                + "Completed at: " + formatTime(run.getCompletedAt()) + "\n\n"
                + "Context: " + contextTitle + "\n\n"
                + "The latest dependency graph is now available for impact analysis and PR review workflows.";

        for (UUID memberId : projectAudienceIds(project.getId(), null)) {
            notificationService.sendNotification(memberId, NotificationCategory.GENERAL, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDependencyAnalysisFailed(ProjectDependencyAnalysisFailedEvent event) {
        ProjectDependencyAnalysisRun run = findDependencyRun(event.analysisRunId());
        if (run == null) {
            return;
        }

        Project project = run.getProject();
        String contextTitle = project.getName() + " dependency graph";
        String subject = "Dependency graph failed - " + project.getName();
        String body = "The dependency graph analysis failed for " + project.getName() + ".\n\n"
                + "Project: " + project.getName() + "\n"
                + "Repositories attempted: " + valueOrDefault(run.getRepoCount(), 0) + "\n"
                + "Status: Failed\n"
                + "Error code: " + valueOrDefault(run.getErrorCode(), "DEPENDENCY_ANALYSIS_FAILED") + "\n\n"
                + "Reason:\n" + valueOrDefault(run.getErrorMessage(), "Dependency analysis failed.") + "\n\n"
                + "Context: " + contextTitle + "\n\n"
                + "Please check repository access tokens and connected repositories, then rerun dependency analysis.";

        for (UUID memberId : projectAudienceIds(project.getId(), null)) {
            notificationService.sendNotification(memberId, NotificationCategory.GENERAL, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onProjectMemberChanged(ProjectMemberChangedEvent event) {
        Project project = projectRepository.findById(event.projectId()).orElse(null);
        if (project == null) {
            log.warn("NotificationEventListener: project {} not found, skipping member notification",
                    event.projectId());
            return;
        }

        String role = projectMemberRepository.findByProject_IdAndUser_Id(event.projectId(), event.userId())
                .map(member -> member.getProjectRole().name())
                .orElse("No longer a member");
        String change = switch (event.changeType()) {
            case ADDED -> "Added";
            case UPDATED -> "Role updated";
            case REMOVED -> "Removed";
        };
        String subject = "Project access updated - " + project.getName();
        String body = "Your project access was updated.\n\n"
                + "Project: " + project.getName() + "\n"
                + "Change: " + change + "\n"
                + "New role: " + role + "\n\n"
                + "You can manage repositories, members, and dependency analysis settings according to your role.";

        notificationService.sendNotification(event.userId(), NotificationCategory.GENERAL, subject, body);
    }

    private Set<UUID> repoAudienceIds(UUID repoId, UUID excludeUserId) {
        return projectRepoAttachmentRepository.findProjectIdsByRepoId(repoId).stream()
                .flatMap(projectId -> projectMemberRepository.findByProject_Id(projectId).stream())
                .filter(this::canReceiveProjectNotification)
                .map(m -> m.getUser().getId())
                .filter(uid -> excludeUserId == null || !uid.equals(excludeUserId))
                .collect(Collectors.toSet());
    }

    private Set<UUID> projectAudienceIds(UUID projectId, UUID excludeUserId) {
        return projectMemberRepository.findByProject_Id(projectId).stream()
                .filter(this::canReceiveProjectNotification)
                .map(m -> m.getUser().getId())
                .filter(uid -> excludeUserId == null || !uid.equals(excludeUserId))
                .collect(Collectors.toSet());
    }

    private boolean canReceiveProjectNotification(ProjectMember member) {
        return member.getStatus() == ProjectMemberStatus.ACTIVE;
    }

    private PullRequest findPR(UUID prId) {
        return pullRequestRepository.findById(prId).orElseGet(() -> {
            log.warn("NotificationEventListener: PR {} not found, skipping notification", prId);
            return null;
        });
    }

    private PullRequestAnalysisRun findAnalysisRun(UUID runId) {
        return analysisRunRepository.findDetailedById(runId).orElseGet(() -> {
            log.warn("NotificationEventListener: analysis run {} not found, skipping notification", runId);
            return null;
        });
    }

    private ProjectDependencyAnalysisRun findDependencyRun(UUID runId) {
        return dependencyAnalysisRunRepository.findWithProjectByAnalysisRunId(runId).orElseGet(() -> {
            log.warn("NotificationEventListener: dependency run {} not found, skipping notification", runId);
            return null;
        });
    }

    private String resolveDisplayName(UUID userId) {
        return userRepository.findById(userId)
                .map(u -> {
                    if (u.getDisplayName() != null && !u.getDisplayName().isBlank()) {
                        return u.getDisplayName().trim();
                    }
                    return u.getEmail();
                })
                .orElse("Unknown user");
    }

    private String projectNamesForRepo(UUID repoId) {
        String names = projectRepoAttachmentRepository.findProjectIdsByRepoId(repoId).stream()
                .flatMap(projectId -> projectMemberRepository.findByProject_Id(projectId).stream())
                .map(member -> member.getProject().getName())
                .distinct()
                .collect(Collectors.joining(", "));
        return names.isBlank() ? "Unknown project" : names;
    }

    private String prTitle(PullRequest pr) {
        return "PR #" + pr.getPrNumber() + ": " + pr.getTitle();
    }

    private String branchLine(PullRequest pr) {
        return valueOrDefault(pr.getSourceBranch(), "unknown") + " -> "
                + valueOrDefault(pr.getTargetBranch(), "unknown");
    }

    private String formatConfidence(Double confidence) {
        if (confidence == null) {
            return "Not available";
        }
        return Math.round(confidence * 100) + "%";
    }

    private String formatSuggestedActions(PullRequestAnalysisRun run) {
        if (run.getSuggestedActions() == null || run.getSuggestedActions().isEmpty()) {
            return "- No suggested actions were returned.";
        }
        return run.getSuggestedActions().stream()
                .map(action -> "- " + action)
                .collect(Collectors.joining("\n"));
    }

    private String formatTime(java.time.Instant instant) {
        if (instant == null) {
            return "Not available";
        }
        return EMAIL_TIME_FORMAT.format(instant.atZone(EMAIL_ZONE));
    }

    private String valueOrDefault(Object value, Object fallback) {
        if (value == null) {
            return String.valueOf(fallback);
        }
        if (value instanceof String text && text.isBlank()) {
            return String.valueOf(fallback);
        }
        return String.valueOf(value);
    }
}
