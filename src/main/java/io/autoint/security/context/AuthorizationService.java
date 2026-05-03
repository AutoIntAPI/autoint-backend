package io.autoint.security.context;

import io.autoint.enums.OrgRole;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.UserRoleName;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.InsufficientOrgRoleException;
import io.autoint.exception.InsufficientProjectRoleException;
import io.autoint.model.entity.PullRequest;
import io.autoint.repository.OrganizationMemberRepository;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.ProjectRepository;
import io.autoint.repository.PullRequestRepository;
import io.autoint.repository.RepoRepository;
import io.autoint.repository.UserRepository;
import io.autoint.util.RoleHierarchyUtils;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AuthorizationService {

    private final OrganizationMemberRepository orgMemberRepo;
    private final ProjectMemberRepository projectMemberRepo;
    private final ProjectRepository projectRepo;
    private final RepoRepository repoRepo;
    private final PullRequestRepository pullRequestRepo;
    private final UserRepository userRepo;

    public AuthorizationService(OrganizationMemberRepository orgMemberRepo,
                               ProjectMemberRepository projectMemberRepo,
                               ProjectRepository projectRepo,
                               RepoRepository repoRepo,
                               PullRequestRepository pullRequestRepo,
                               UserRepository userRepo) {
        this.orgMemberRepo = orgMemberRepo;
        this.projectMemberRepo = projectMemberRepo;
        this.projectRepo = projectRepo;
        this.repoRepo = repoRepo;
        this.pullRequestRepo = pullRequestRepo;
        this.userRepo = userRepo;
    }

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

    // ── Org-level ───────────────────────────────────────────────────────

    /**
     * Throws ForbiddenActionException if user is not a member of the organization.
     * System admins bypass this check.
     */
    public void requireOrgMembership(UUID orgId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        if (!orgMemberRepo.existsByOrganizationIdAndUserId(orgId, userId)) {
            throw new ForbiddenActionException("You are not a member of this organization.");
        }
    }

    /**
     * Throws InsufficientOrgRoleException if user doesn't have at least one of the minimum roles.
     * System admins bypass this check.
     */
    public void requireOrgRole(UUID orgId, UUID userId, OrgRole... minimumRoles) {
        if (isSystemAdmin(userId)) {
            return;
        }
        OrgRole actual = orgMemberRepo.findRoleByOrgIdAndUserId(orgId, userId)
            .orElseThrow(() -> new ForbiddenActionException("You are not a member of this organization."));
        for (OrgRole min : minimumRoles) {
            if (RoleHierarchyUtils.hasMinimumOrgRole(actual, min)) {
                return;
            }
        }
        throw new InsufficientOrgRoleException(
            "Insufficient organization role. Required one of: " + Arrays.toString(minimumRoles));
    }

    /**
     * Throws InsufficientOrgRoleException if user is not an ORG_OWNER.
     */
    public void requireOrgOwner(UUID orgId, UUID userId) {
        requireOrgRole(orgId, userId, OrgRole.ORG_OWNER);
    }


    /**
     * Throws ForbiddenActionException if both users are not members of the same
     * organization.
     * System admins bypass this check.
     */
    public void requireSameOrganization(UUID callerId, UUID targetUserId) {
        if (isSystemAdmin(callerId)) {
            return;
        }

        List<UUID> callerOrgIds = orgMemberRepo.findOrganizationIdsByUserId(callerId);

        if (callerOrgIds.isEmpty()) {
            throw new ForbiddenActionException("You are not a member of any organization.");
        }

        boolean shareOrg = orgMemberRepo.existsByOrganizationIdInAndUserId(callerOrgIds, targetUserId);

        if (!shareOrg) {
            throw new ForbiddenActionException("You and the target user do not share a common organization.");
        }
    }

    /**
     * Throws ForbiddenActionException if the target user is not a member of the
     * given organization.
     * System admins bypass this check.
     */
    public void requireUserInOrg(UUID orgId, UUID targetUserId) {
        if (isSystemAdmin(targetUserId)) {
            return;
        }
        if (!orgMemberRepo.existsByOrganizationIdAndUserId(orgId, targetUserId)) {
            throw new ForbiddenActionException("The target user is not a member of this organization.");
        }
    }

    /**
     * Throws ForbiddenActionException if caller and target are not both members
     * of the given specific organization.
     * System admins bypass this check.
     */
    public void requireBothInOrg(UUID orgId, UUID callerId, UUID targetUserId) {
        requireOrgMembership(orgId, callerId);
        requireUserInOrg(orgId, targetUserId);
    }
    // ── Project-level ───────────────────────────────────────────────────

    /**
     * Throws ForbiddenActionException if user is not a member of the project.
     * System admins bypass this check.
     */
    public void requireProjectMembership(UUID projectId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        if (!projectMemberRepo.existsByProjectIdAndUserId(projectId, userId)) {
            throw new ForbiddenActionException("You are not a member of this project.");
        }
    }

    /**
     * Throws InsufficientProjectRoleException if user doesn't have at least one of the minimum roles.
     * System admins bypass this check.
     */
    public void requireProjectRole(UUID projectId, UUID userId, ProjectRole... minimumRoles) {
        if (isSystemAdmin(userId)) {
            return;
        }
        ProjectRole actual = projectMemberRepo.findRoleByProjectIdAndUserId(projectId, userId)
            .orElseThrow(() -> new ForbiddenActionException("You are not a member of this project."));
        for (ProjectRole min : minimumRoles) {
            if (RoleHierarchyUtils.hasMinimumProjectRole(actual, min)) {
                return;
            }
        }
        throw new InsufficientProjectRoleException(
            "Insufficient project role. Required one of: " + Arrays.toString(minimumRoles));
    }

    /**
     * Throws InsufficientProjectRoleException if user is not a PROJECT_OWNER.
     */
    public void requireProjectOwner(UUID projectId, UUID userId) {
        requireProjectRole(projectId, userId, ProjectRole.PROJECT_OWNER);
    }

    // ── Repo-level ──────────────────────────────────────────────────────

    /**
     * Throws ForbiddenActionException if user is not a member of the organization
     * that owns this repository.
     * System admins bypass this check.
     */
    public void requireRepoAccess(UUID repoId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        UUID orgId = repoRepo.findById(repoId)
            .map(r -> r.getOrganizationId())
            .orElseThrow(() -> new ForbiddenActionException("Repository not found."));
        requireOrgMembership(orgId, userId);
    }

    /**
     * Throws InsufficientOrgRoleException if user does not have ORG_ADMIN or ORG_OWNER
     * in the organization that owns this repository.
     * System admins bypass this check.
     */
    public void requireRepoWriteAccess(UUID repoId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        UUID orgId = repoRepo.findById(repoId)
            .map(r -> r.getOrganizationId())
            .orElseThrow(() -> new ForbiddenActionException("Repository not found."));
        requireOrgRole(orgId, userId, OrgRole.ORG_ADMIN, OrgRole.ORG_OWNER);
    }

    // ── Cross-entity ────────────────────────────────────────────────────

    /**
     * Throws ForbiddenActionException if the project doesn't belong to the organization.
     */
    public void requireProjectBelongsToOrg(UUID projectId, UUID orgId) {
        boolean belongs = projectRepo.existsByIdAndOrganization_Id(projectId, orgId);
        if (!belongs) {
            throw new ForbiddenActionException("Project does not belong to the specified organization.");
        }
    }

    /**
     * Throws ForbiddenActionException if the repository doesn't belong to the organization.
     */
    public void requireRepoBelongsToOrg(UUID repoId, UUID orgId) {
        boolean belongs = repoRepo.existsByIdAndOrganizationId(repoId, orgId);
        if (!belongs) {
            throw new ForbiddenActionException("Repository does not belong to the specified organization.");
        }
    }

    // ── PR-level ────────────────────────────────────────────────────────

    /**
     * Throws ForbiddenActionException if user is not a member of the organization
     * that owns the repository containing this PR.
     * System admins bypass this check.
     */
    public void requirePRAccess(UUID prId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        PullRequest pr = pullRequestRepo.findById(prId)
            .orElseThrow(() -> new ForbiddenActionException("Pull request not found."));
        requireOrgMembership(pr.getRepo().getOrganizationId(), userId);
    }

    /**
     * Throws InsufficientOrgRoleException if user does not have at least DEVELOPER
     * in the organization that owns the PR's repository.
     * System admins bypass this check.
     */
    public void requirePRWriteAccess(UUID prId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        PullRequest pr = pullRequestRepo.findById(prId)
            .orElseThrow(() -> new ForbiddenActionException("Pull request not found."));
        requireOrgRole(pr.getRepo().getOrganizationId(), userId, OrgRole.DEVELOPER, OrgRole.ORG_ADMIN, OrgRole.ORG_OWNER);
    }
}
