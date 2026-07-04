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

import io.autoint.entity.Organization;
import io.autoint.entity.Project;
import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.entity.ProjectMember;
import io.autoint.entity.PullRequest;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.entity.Repo;
import io.autoint.entity.User;
import io.autoint.entity.UserPreferences;
import io.autoint.enums.NotificationType;
import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.event.OrganizationCreatedEvent;
import io.autoint.event.OrganizationDeletedEvent;
import io.autoint.event.OrganizationUpdatedEvent;
import io.autoint.event.PRAnalysisCompletedEvent;
import io.autoint.event.PRAnalysisFailedEvent;
import io.autoint.event.PRAnalysisQueuedEvent;
import io.autoint.event.PRApprovedEvent;
import io.autoint.event.PRBlockedEvent;
import io.autoint.event.PRCommentAddedEvent;
import io.autoint.event.ProjectCreatedEvent;
import io.autoint.event.ProjectDeletedEvent;
import io.autoint.event.ProjectDependencyAnalysisCompletedEvent;
import io.autoint.event.ProjectDependencyAnalysisFailedEvent;
import io.autoint.event.ProjectMemberChangedEvent;
import io.autoint.event.ProjectReposUpdatedEvent;
import io.autoint.event.ProjectUpdatedEvent;
import io.autoint.event.RepoDeletedEvent;
import io.autoint.event.RepoDisconnectedEvent;
import io.autoint.event.RepoInstalledEvent;
import io.autoint.event.RepoReconnectedEvent;
import io.autoint.event.RepoUpdatedEvent;
import io.autoint.event.WebhookPRAnalysisRequestedEvent;
import io.autoint.event.WebhookReceivedEvent;
import io.autoint.event.WebhookRefreshedEvent;
import io.autoint.repository.organization.OrganizationMemberRepository;
import io.autoint.repository.organization.OrganizationRepository;
import io.autoint.repository.project.ProjectDependencyAnalysisRunRepository;
import io.autoint.repository.project.ProjectMemberRepository;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.repository.pullrequest.PullRequestAnalysisRunRepository;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.repo.RepoRepository;
import io.autoint.repository.user.UserPreferencesRepository;
import io.autoint.repository.user.UserRepository;
import io.autoint.service.email.EmailService;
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
    private static final DateTimeFormatter EMAIL_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final NotificationService notificationService;
    private final PullRequestRepository pullRequestRepository;
    private final PullRequestAnalysisRunRepository analysisRunRepository;
    private final ProjectDependencyAnalysisRunRepository dependencyAnalysisRunRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectRepoAttachmentRepository projectRepoAttachmentRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final RepoRepository repoRepository;

    private final EmailService emailService;
    private final UserPreferencesRepository userPreferencesRepository;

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
            notificationService.sendNotification(memberId, NotificationType.PULL_REQUEST, subject, body);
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
            notificationService.sendNotification(memberId, NotificationType.PULL_REQUEST, subject, body);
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
            notificationService.sendNotification(memberId, NotificationType.PR_ANALYSIS, subject, body);
            sendEmail(memberId,subject, body);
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

        for (UUID memberId : repoAudienceIds(pr.getRepo().getId(), null)) {
            notificationService.sendNotification(memberId, NotificationType.PR_ANALYSIS, subject, body);
            sendEmail(memberId, subject, body);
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
            notificationService.sendNotification(memberId, NotificationType.PR_ANALYSIS, subject, body);
            sendEmail(memberId, subject, body);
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
            notificationService.sendNotification(memberId, NotificationType.DEPENDENCY_ANALYSIS, subject, body);
            sendEmail(memberId, subject, body);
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
            notificationService.sendNotification(memberId, NotificationType.DEPENDENCY_ANALYSIS, subject, body);
            sendEmail(memberId, subject, body);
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

        notificationService.sendNotification(event.userId(), NotificationType.PROJECT_ACCESS, subject, body, true); // mandatory
    }

    
    private Set<UUID> orgAdminAudienceIds(UUID orgId, UUID excludeUserId) {
        return organizationMemberRepository.findAllByOrganizationId(orgId).stream()
                .filter(m -> m.getRole() == OrganizationMemberRole.OWNER || m.getRole() == OrganizationMemberRole.ADMIN)
                .map(m -> m.getUser().getId())
                .filter(uid -> excludeUserId == null || !uid.equals(excludeUserId))
                .collect(Collectors.toSet());
    }

    private Set<UUID> projectAdminAudienceIds(UUID projectId, UUID excludeUserId) {
        return projectMemberRepository.findByProject_Id(projectId).stream()
                .filter(this::canReceiveProjectNotification)
                .filter(m -> m.getProjectRole() == ProjectRole.OWNER || m.getProjectRole() == ProjectRole.ADMIN)
                .map(m -> m.getUser().getId())
                .filter(uid -> excludeUserId == null || !uid.equals(excludeUserId))
                .collect(Collectors.toSet());
    }

    
    // ── Organization Events ───────────────────────────────────────────────────

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrganizationCreated(OrganizationCreatedEvent event) {
        Organization org = organizationRepository.findById(event.orgId()).orElse(null);
        if (org == null) return;
        String subject = "Organization created: " + org.getName();
        String body = "The organization '" + org.getName() + "' was successfully created.";
        for (UUID memberId : orgAdminAudienceIds(org.getId(), null)) {
            notificationService.sendNotification(memberId, NotificationType.ORGANIZATION, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrganizationDeleted(OrganizationDeletedEvent event) {
        // Org is already deleted, we might not have its name unless we pass it in event
        String subject = "Organization deleted";
        String body = "An organization you managed has been deleted.";
        // We can't query members anymore since it's deleted. Ideally, the event should hold the audience.
        // For now, we notify the user who deleted it if they are known.
        if (event.deletedBy() != null) {
            notificationService.sendNotification(event.deletedBy(), NotificationType.ORGANIZATION, subject, body, true);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrganizationUpdated(OrganizationUpdatedEvent event) {
        Organization org = organizationRepository.findById(event.orgId()).orElse(null);
        if (org == null) return;
        String subject = "Organization updated: " + org.getName();
        String body = "The details for organization '" + org.getName() + "' have been updated.";
        for (UUID memberId : orgAdminAudienceIds(org.getId(), event.updatedBy())) {
            notificationService.sendNotification(memberId, NotificationType.ORGANIZATION, subject, body);
        }
    }

    // ── Project Events ────────────────────────────────────────────────────────

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onProjectCreated(ProjectCreatedEvent event) {
        Project project = projectRepository.findById(event.projectId()).orElse(null);
        if (project == null) return;
        String subject = "Project created: " + project.getName();
        String body = "The project '" + project.getName() + "' was successfully created.";
        for (UUID memberId : projectAdminAudienceIds(project.getId(), null)) {
            notificationService.sendNotification(memberId, NotificationType.PROJECT_ACCESS, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onProjectDeleted(ProjectDeletedEvent event) {
        String subject = "Project deleted";
        String body = "A project you managed has been deleted.";
        if (event.deletedBy() != null) {
            notificationService.sendNotification(event.deletedBy(), NotificationType.PROJECT_ACCESS, subject, body, true); // mandatory
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onProjectUpdated(ProjectUpdatedEvent event) {
        Project project = projectRepository.findById(event.projectId()).orElse(null);
        if (project == null) return;
        String subject = "Project updated: " + project.getName();
        String body = "The details for project '" + project.getName() + "' have been updated.";
        for (UUID memberId : projectAdminAudienceIds(project.getId(), event.updatedBy())) {
            notificationService.sendNotification(memberId, NotificationType.PROJECT_ACCESS, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onProjectReposUpdated(ProjectReposUpdatedEvent event) {
        Project project = projectRepository.findById(event.projectId()).orElse(null);
        if (project == null) return;
        String subject = "Project repositories updated: " + project.getName();
        String body = "The connected repositories for project '" + project.getName() + "' have been updated.";
        for (UUID memberId : projectAdminAudienceIds(project.getId(), event.userId())) {
            notificationService.sendNotification(memberId, NotificationType.PROJECT_ACCESS, subject, body);
        }
    }

    // ── Repository Events ─────────────────────────────────────────────────────

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRepoInstalled(RepoInstalledEvent event) {
        Repo repo = repoRepository.findById(event.getRepoId()).orElse(null);
        if (repo == null) return;
        String subject = "Repository installed: " + repo.getFullName();
        String body = "The repository '" + repo.getFullName() + "' has been installed and is ready for analysis.";
        // We might not have project attachments yet, so notify org admins?
        // Or notify the installer.
        if (event.getInstalledBy() != null) {
            notificationService.sendNotification(event.getInstalledBy(), NotificationType.REPOSITORY, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRepoDeleted(RepoDeletedEvent event) {
        String subject = "Repository deleted";
        String body = "A connected repository has been deleted from the system.";
        if (event.deletedBy() != null) {
            notificationService.sendNotification(event.deletedBy(), NotificationType.REPOSITORY, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRepoUpdated(RepoUpdatedEvent event) {
        Repo repo = repoRepository.findById(event.repoId()).orElse(null);
        if (repo == null) return;
        String subject = "Repository updated: " + repo.getFullName();
        String body = "The details for repository '" + repo.getFullName() + "' have been updated.";
        for (UUID memberId : repoAudienceIds(event.repoId(), event.updatedBy())) {
            notificationService.sendNotification(memberId, NotificationType.REPOSITORY, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRepoDisconnected(RepoDisconnectedEvent event) {
        Repo repo = repoRepository.findById(event.getRepoId()).orElse(null);
        if (repo == null) return;
        String subject = "Repository disconnected: " + repo.getFullName();
        String body = "The repository '" + repo.getFullName() + "' has been disconnected. PR Analysis will no longer run.";
        for (UUID memberId : repoAudienceIds(event.getRepoId(), event.getDisconnectedBy())) {
            notificationService.sendNotification(memberId, NotificationType.REPOSITORY, subject, body, true); // mandatory
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRepoReconnected(RepoReconnectedEvent event) {
        Repo repo = repoRepository.findById(event.getRepoId()).orElse(null);
        if (repo == null) return;
        String subject = "Repository reconnected: " + repo.getFullName();
        String body = "The repository '" + repo.getFullName() + "' has been successfully reconnected.";
        for (UUID memberId : repoAudienceIds(event.getRepoId(), event.getReconnectedBy())) {
            notificationService.sendNotification(memberId, NotificationType.REPOSITORY, subject, body);
            sendEmail(memberId, subject, body);
        }
    }

    // ── Pull Request Events ───────────────────────────────────────────────────

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPRCommentAdded(PRCommentAddedEvent event) {
        PullRequest pr = findPR(event.getPrId());
        if (pr == null) return;
        String subject = "New comment on PR #" + pr.getPrNumber();
        String body = "A new comment was added to PR #" + pr.getPrNumber() + " in " + pr.getRepo().getFullName() + ".";
        for (UUID memberId : repoAudienceIds(pr.getRepo().getId(), event.getAuthorId())) {
            notificationService.sendNotification(memberId, NotificationType.PULL_REQUEST, subject, body);
        }
    }

    // ── Webhook Events ────────────────────────────────────────────────────────

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onWebhookPRAnalysisRequested(WebhookPRAnalysisRequestedEvent event) {
        Repo repo = repoRepository.findById(event.repoId()).orElse(null);
        if (repo == null) return;
        String subject = "Webhook: PR Analysis Requested";
        String body = "A PR analysis has been requested via webhook for " + repo.getFullName() + ".";
        // Notify nobody by default, or just org admins? We'll notify repo audience but as SYSTEM without email.
        for (UUID memberId : repoAudienceIds(event.repoId(), null)) {
            notificationService.sendNotification(memberId, NotificationType.SYSTEM, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onWebhookReceived(WebhookReceivedEvent event) {
        // System level log
        Repo repo = repoRepository.findById(event.getRepoId()).orElse(null);
        if (repo == null) return;
        String subject = "Webhook received: " + event.getEventType();
        String body = "A webhook of type '" + event.getEventType() + "' was received for " + repo.getFullName() + ".";
        for (UUID memberId : repoAudienceIds(event.getRepoId(), null)) {
            notificationService.sendNotification(memberId, NotificationType.SYSTEM, subject, body);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onWebhookRefreshed(WebhookRefreshedEvent event) {
        Repo repo = repoRepository.findById(event.getRepoId()).orElse(null);
        if (repo == null) return;
        String subject = "Webhook configuration refreshed";
        String body = "The webhook configuration for " + repo.getFullName() + " was refreshed.";
        for (UUID memberId : repoAudienceIds(event.getRepoId(), event.getRefreshedBy())) {
            notificationService.sendNotification(memberId, NotificationType.SYSTEM, subject, body);
        }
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

    private void sendEmail(UUID userId, String subject, String body) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            log.warn("sendEmail: user {} not found, skipping", userId);
            return;
        }

        UserPreferences prefs = userPreferencesRepository.findByUserId(userId)
                .orElse(null);

        boolean emailOn = prefs == null || prefs.isEmailNotifications();

        if (emailOn && user.getEmail() != null) {
            emailService.sendEmailNotification(user.getEmail(), subject, body);
        }
    }
}
