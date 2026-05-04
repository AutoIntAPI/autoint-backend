package io.autoint.security.context;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.UserRoleName;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.InsufficientProjectRoleException;
import io.autoint.model.entity.OrganizationMember;
import io.autoint.model.entity.ProjectMember;
import io.autoint.model.entity.PullRequest;
import io.autoint.repository.OrganizationMemberRepository;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.ProjectRepository;
import io.autoint.repository.PullRequestRepository;
import io.autoint.repository.RepoRepository;
import io.autoint.repository.UserRepository;
import io.autoint.util.RoleHierarchyUtils;
import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class AuthorizationService {

    private final ProjectMemberRepository projectMemberRepo;
    private final RepoRepository repoRepo;
    private final PullRequestRepository pullRequestRepo;
    private final UserRepository userRepo;
    private final OrganizationMemberRepository organizationMemberRepo;

    // ── Identity ────────────────────────────────────────────────────────

    /**
     * Throws ForbiddenActionException if the authenticated user's ID
     * does not match the given targetUserId.
     * System admins bypass this check.
     */
    public void requireSelf(UUID targetUserId, UUID callerId) {
        if (isSystemAdmin(callerId)) {
            return;
        }
        if (!callerId.equals(targetUserId)) {
            throw new ForbiddenActionException("You are not allowed to perform this action on another user.");
        }
    }

    /**
     * Returns true if the authenticated user's ID matches the given targetUserId.
     * System admins always return true.
     */
    public boolean isSelf(UUID targetUserId, UUID callerId) {
        return isSystemAdmin(callerId) || callerId.equals(targetUserId);
    }

    // ── System Admin ────────────────────────────────────────────────────

    /**
     * Returns true if the user is a system admin.
     */
    public boolean isSystemAdmin(UUID userId) {
        return userRepo.findById(userId)
            .map(u -> u.getRoles() != null && u.getRoles().contains(UserRoleName.ADMIN))
            .orElse(false);
    }

    /**
     * Throws ForbiddenActionException if the user is not a system admin.
     */
    public void requireSystemAdmin(UUID userId) {
        if (!isSystemAdmin(userId)) {
            throw new ForbiddenActionException("This action requires system administrator privileges.");
        }
    }


    // ── requireRole overloads ────────────────────────────────────────────

    /**
     * Throws ForbiddenActionException if the caller does not hold at least one
     * of the required OrganizationMemberRoles in the given organization.
     * System admins bypass this check.
     */
    public void requireRole(UUID callerId, UUID organizationId, OrganizationMemberRole... requiredRoles) {
        if (isSystemAdmin(callerId)) {
            return;
        }
        OrganizationMemberRole actualRole = organizationMemberRepo
                .findByOrganizationIdAndUserId(organizationId, callerId)
                .map(OrganizationMember::getRole)
                .orElseThrow(() -> new ForbiddenActionException("You are not a member of this organization."));

        for (OrganizationMemberRole required : requiredRoles) {
            if (actualRole == required) {
                return;
            }
        }
        throw new ForbiddenActionException(
                "Insufficient organization role. Required one of: " + Arrays.toString(requiredRoles));
    }

    /**
     * Throws ForbiddenActionException if the caller does not hold at least one
     * of the required ProjectMemberRoles in the given project.
     * System admins bypass this check.
     */
    public void requireRole(UUID callerId, UUID projectId, ProjectRole... requiredRoles) {
        if (isSystemAdmin(callerId)) {
            return;
        }
        ProjectRole actualRole = projectMemberRepo
                .findByProjectIdAndUserId(projectId, callerId)
                .map(ProjectMember::getProjectRole)
                .orElseThrow(() -> new ForbiddenActionException("You are not a member of this project."));

        for (ProjectRole required : requiredRoles) {
            if (actualRole == required) {
                return;
            }
        }
        throw new ForbiddenActionException(
                "Insufficient project role. Required one of: " + Arrays.toString(requiredRoles));
    }

    // ── Repo-level ──────────────────────────────────────────────────────

    /**
     * Throws ForbiddenActionException if user is not a member of any project in the organization
     * that owns this repository.
     * System admins bypass this check.
     */
    public void requireRepoAccess(UUID repoId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        // REVIEW
        UUID projectId = repoRepo.findById(repoId)
            .map(r -> r.getOrganizationId())
            .orElseThrow(() -> new ForbiddenActionException("Repository not found."));

        requireRole(userId, 
                projectId, ProjectRole.ADMIN, ProjectRole.OWNER, ProjectRole.VIEWER, ProjectRole.CONTRIBUTOR);
    }

    /**
     * Throws InsufficientProjectRoleException if user does not have ADMIN or OWNER
     * in any project within the organization that owns this repository.
     * System admins bypass this check.
     */
    public void requireRepoWriteAccess(UUID repoId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        UUID orgId = repoRepo.findById(repoId)
            .map(r -> r.getOrganizationId())
            .orElseThrow(() -> new ForbiddenActionException("Repository not found."));
        // Note: repo-level write access is currently defined as having at least CONTRIBUTOR in any project within the org.
        requireRole(userId, orgId, ProjectRole.ADMIN, ProjectRole.OWNER, ProjectRole.CONTRIBUTOR);
    }

    // ── PR-level ────────────────────────────────────────────────────────

    /**
     * Throws ForbiddenActionException if user is not a member of any project in the organization
     * that owns the repository containing this PR.
     * System admins bypass this check.
     */
    public void requirePRAccess(UUID prId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        PullRequest pr = pullRequestRepo.findById(prId)
            .orElseThrow(() -> new ForbiddenActionException("Pull request not found."));
        // TODO: GET PROJECT ID FROM PR REPO 
        // requireRole(userId, projectId, ProjectRole.ADMIN, ProjectRole.OWNER, ProjectRole.VIEWER, ProjectRole.CONTRIBUTOR);
    }

    /**
     * Throws InsufficientProjectRoleException if user does not have at least CONTRIBUTOR
     * in any project within the organization that owns the PR's repository.
     * System admins bypass this check.
     */
    public void requirePRWriteAccess(UUID prId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        PullRequest pr = pullRequestRepo.findById(prId)
            .orElseThrow(() -> new ForbiddenActionException("Pull request not found."));
        // TODO: GET PROJECT ID FROM PR REPO
        // requireRole(userId, projectId, ProjectRole.ADMIN, ProjectRole.OWNER,
        // ProjectRole.VIEWER, ProjectRole.CONTRIBUTOR);

    }

}
