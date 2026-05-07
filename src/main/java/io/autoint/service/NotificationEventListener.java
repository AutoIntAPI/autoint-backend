package io.autoint.service;

import io.autoint.enums.NotificationCategory;
import io.autoint.event.PRAnalysisQueuedEvent;
import io.autoint.event.PRApprovedEvent;
import io.autoint.event.PRBlockedEvent;
import io.autoint.event.PRCommentAddedEvent;
import io.autoint.model.entity.PRComment;
import io.autoint.model.entity.ProjectMember;
import io.autoint.model.entity.PullRequest;
import io.autoint.model.entity.User;
import io.autoint.repository.PRCommentRepository;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.PullRequestRepository;
import io.autoint.repository.RepoRepository;
import io.autoint.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Listens to PR-lifecycle Spring application events and sends real notifications
 * to all relevant users through their configured channels (email / Slack),
 * respecting each user's {@code UserPreferences}.
 *
 * <p>Each handler is {@code @Async} so the publishing thread (e.g. the HTTP request
 * that triggered the approve/block) is never held up by outbound I/O.
 *
 * <p><b>Who gets notified per event:</b>
 * <ul>
 *   <li>{@link PRApprovedEvent}   — every active project member who has access to the repo</li>
 *   <li>{@link PRBlockedEvent}    — same audience; uses the BREAKING_CHANGE category so
 *                                   {@code breakingChangeAlerts} is respected</li>
 *   <li>{@link PRAnalysisQueuedEvent} — the user who triggered the analysis (approver / actor)</li>
 *   <li>{@link PRCommentAddedEvent}   — only the explicitly mentioned users</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private final NotificationService notificationService;
    private final PullRequestRepository pullRequestRepository;
    private final PRCommentRepository prCommentRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final RepoRepository repoRepository;
    private final UserRepository userRepository;

    // ── PR approved ───────────────────────────────────────────────────────────

    @Async
    @EventListener
    public void onPRApproved(PRApprovedEvent event) {
        PullRequest pr = findPR(event.getPrId());
        if (pr == null) return;

        String approverName = resolveDisplayName(event.getApprovedBy());
        String subject = "PR #" + pr.getPrNumber() + " approved — " + pr.getTitle();
        String body = "Pull request \"" + pr.getTitle() + "\" (#" + pr.getPrNumber() + ") "
                + "in " + pr.getRepo().getFullName() + " was approved by " + approverName + ".\n\n"
                + "Source → Target: " + pr.getSourceBranch() + " → " + pr.getTargetBranch();

        for (UUID memberId : repoAudienceIds(event.getRepoId(), event.getApprovedBy())) {
            notificationService.sendNotification(memberId, NotificationCategory.GENERAL, subject, body);
        }
    }

    // ── PR blocked ────────────────────────────────────────────────────────────

    @Async
    @EventListener
    public void onPRBlocked(PRBlockedEvent event) {
        PullRequest pr = findPR(event.getPrId());
        if (pr == null) return;

        String blockerName = resolveDisplayName(event.getBlockedBy());
        String subject = "PR #" + pr.getPrNumber() + " blocked — " + pr.getTitle();
        String body = "Pull request \"" + pr.getTitle() + "\" (#" + pr.getPrNumber() + ") "
                + "in " + pr.getRepo().getFullName() + " was blocked by " + blockerName + ".\n\n"
                + "Reason: " + (event.getReason() != null ? event.getReason() : "No reason provided") + "\n\n"
                + "Source → Target: " + pr.getSourceBranch() + " → " + pr.getTargetBranch();

        // BREAKING_CHANGE category: respects the user's breakingChangeAlerts toggle
        for (UUID memberId : repoAudienceIds(event.getRepoId(), event.getBlockedBy())) {
            notificationService.sendNotification(memberId, NotificationCategory.BREAKING_CHANGE, subject, body);
        }
    }

    // ── PR analysis queued ────────────────────────────────────────────────────

    @Async
    @EventListener
    public void onPRAnalysisQueued(PRAnalysisQueuedEvent event) {
        PullRequest pr = findPR(event.getPrId());
        if (pr == null) return;

        // Notify the repo members that analysis has started so they know to check back.
        String subject = "Analysis started — PR #" + pr.getPrNumber() + ": " + pr.getTitle();
        String body = "Analysis has been queued for pull request \"" + pr.getTitle()
                + "\" (#" + pr.getPrNumber() + ") in " + pr.getRepo().getFullName() + ".\n\n"
                + "Job ID: " + event.getAnalysisJobId() + "\n"
                + "You will receive another notification once the results are ready.";

        for (UUID memberId : repoAudienceIds(event.getRepoId(), null)) {
            notificationService.sendNotification(memberId, NotificationCategory.GENERAL, subject, body);
        }
    }

    // ── PR comment with mentions ──────────────────────────────────────────────

    @Async
    @EventListener
    public void onPRCommentAdded(PRCommentAddedEvent event) {
        List<UUID> mentions = event.getMentions();
        if (mentions == null || mentions.isEmpty()) return;

        PullRequest pr = findPR(event.getPrId());
        if (pr == null) return;

        Optional<PRComment> commentOpt = prCommentRepository.findById(event.getCommentId());
        String commentPreview = commentOpt
                .map(c -> truncate(c.getContent(), 200))
                .orElse("(comment not found)");

        String authorName = resolveDisplayName(event.getAuthorId());
        String subject = "You were mentioned in PR #" + pr.getPrNumber() + " — " + pr.getTitle();
        String body = authorName + " mentioned you in a comment on pull request \""
                + pr.getTitle() + "\" (#" + pr.getPrNumber() + ") "
                + "in " + pr.getRepo().getFullName() + ".\n\n"
                + "Comment:\n" + commentPreview;

        // Only notify the mentioned users — not the whole project audience
        for (UUID mentionedUserId : mentions) {
            // Skip notifying the author about their own mention
            if (mentionedUserId.equals(event.getAuthorId())) continue;
            notificationService.sendNotification(mentionedUserId, NotificationCategory.GENERAL, subject, body);
        }
    }

    // ── private helpers ───────────────────────────────────────────────────────

    /**
     * Returns the set of user IDs who are active members of any project that contains
     * the given repo, optionally excluding one actor (e.g. the approver/blocker who
     * already knows what they just did).
     */
    private Set<UUID> repoAudienceIds(UUID repoId, UUID excludeUserId) {
        return repoRepository.findProjectIdById(repoId)
                .map(projectId -> projectMemberRepository.findByProject_Id(projectId).stream()
                        .map(m -> m.getUser().getId())
                        .filter(uid -> excludeUserId == null || !uid.equals(excludeUserId))
                        .collect(Collectors.toSet()))
                .orElse(Set.of());
    }

    private PullRequest findPR(UUID prId) {
        return pullRequestRepository.findById(prId).orElseGet(() -> {
            log.warn("NotificationEventListener: PR {} not found, skipping notification", prId);
            return null;
        });
    }

    private String resolveDisplayName(UUID userId) {
        return userRepository.findById(userId)
                .map(u -> {
                    if (u.getFirstName() != null && !u.getFirstName().isBlank()) {
                        String full = u.getFirstName().trim();
                        if (u.getLastName() != null && !u.getLastName().isBlank()) {
                            full += " " + u.getLastName().trim();
                        }
                        return full;
                    }
                    return u.getUsername();
                })
                .orElse("Unknown user");
    }

    private String truncate(String text, int maxLength) {
        if (text == null) return "";
        return text.length() <= maxLength ? text : text.substring(0, maxLength) + "…";
    }
}
