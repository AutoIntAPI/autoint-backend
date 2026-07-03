package io.autoint.security.context;

import java.util.Arrays;
import java.util.UUID;

import org.springframework.stereotype.Service;

import io.autoint.entity.OrganizationMember;
import io.autoint.entity.ProjectMember;
import io.autoint.entity.Project;
import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.UserRoleName;
import io.autoint.exception.ForbiddenException;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.organization.OrganizationMemberRepository;
import io.autoint.repository.project.ProjectMemberRepository;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.repository.user.UserRepository;
import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class AuthorizationService {

    private final ProjectMemberRepository projectMemberRepo;
    private final ProjectRepoAttachmentRepository projectRepoAttachmentRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepo;
    private final OrganizationMemberRepository organizationMemberRepo;

    // ── Identity ────────────────────────────────────────────────────────

    /**
     * Throws ForbiddenException if the authenticated user's ID
     * does not match the given targetUserId.
     * System admins bypass this check.
     */
    public void requireSelf(UUID targetUserId, UUID callerId) {
        if (isSystemAdmin(callerId)) {
            return;
        }
        if (!callerId.equals(targetUserId)) {
            throw new ForbiddenException("You are not allowed to perform this action on another user.");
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
     * Throws ForbiddenException if the user is not a system admin.
     */
    public void requireSystemAdmin(UUID userId) {
        if (!isSystemAdmin(userId)) {
            throw new ForbiddenException("This action requires system administrator privileges.");
        }
    }

    // ── requireRole overloads ────────────────────────────────────────────

    /**
     * Throws ForbiddenException if the caller does not hold at least one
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
                .orElseThrow(() -> new ForbiddenException("You are not a member of this organization."));

        for (OrganizationMemberRole required : requiredRoles) {
            if (actualRole == required) {
                return;
            }
        }
        throw new ForbiddenException(
                "Insufficient organization role. Required one of: " + Arrays.toString(requiredRoles));
    }

    /**
     * Throws ForbiddenException if the caller does not hold at least one
     * of the required ProjectMemberRoles in the given project.
     * System admins bypass this check.
     */
    public void requireRole(UUID callerId, UUID projectId, ProjectRole... requiredRoles) {
        if (isSystemAdmin(callerId)) {
            return;
        }
        if (hasOrganizationAdminAccessToProject(callerId, projectId)) {
            return;
        }
        if (allowsOrganizationProjectReadAccess(requiredRoles) && hasOrganizationAccessToProject(callerId, projectId)) {
            return;
        }
        ProjectRole actualRole = projectMemberRepo
                .findByProject_IdAndUser_Id(projectId, callerId)
                .map(ProjectMember::getProjectRole)
                .orElseThrow(() -> new ForbiddenException("You are not a member of this project."));

        for (ProjectRole required : requiredRoles) {
            if (actualRole == required) {
                return;
            }
        }
        throw new ForbiddenException(
                "Insufficient project role. Required one of: " + Arrays.toString(requiredRoles));
    }

    public boolean isOrganizationMember(UUID callerId, UUID organizationId) {
        return isSystemAdmin(callerId)
                || organizationMemberRepo.existsByOrganizationIdAndUserId(organizationId, callerId);
    }

    public boolean hasProjectAccessInOrganization(UUID callerId, UUID organizationId) {
        return isSystemAdmin(callerId)
                || isOrganizationMember(callerId, organizationId)
                || !projectMemberRepo.findProjectsByOrgIdAndUserId(organizationId, callerId).isEmpty();
    }

    public boolean hasOrganizationAccessToProject(UUID callerId, UUID projectId) {
        if (isSystemAdmin(callerId)) {
            return true;
        }
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
        return organizationMemberRepo.existsByOrganizationIdAndUserId(project.getOrganization().getId(), callerId);
    }

    public boolean hasOrganizationAdminAccessToProject(UUID callerId, UUID projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
        return organizationMemberRepo.existsByOrganizationIdAndUserIdAndRoleIn(
                project.getOrganization().getId(), 
                callerId, 
                Arrays.asList(OrganizationMemberRole.OWNER, OrganizationMemberRole.ADMIN));
    }

    public boolean hasOrganizationAdminAccessToPR(UUID callerId, UUID prId) {
        return organizationMemberRepo.existsByUserIdAndPullRequestProjectOrganizationAndRoleIn(
                callerId, 
                prId, 
                Arrays.asList(OrganizationMemberRole.OWNER, OrganizationMemberRole.ADMIN));
    }

    private boolean allowsOrganizationProjectReadAccess(ProjectRole... requiredRoles) {
        for (ProjectRole requiredRole : requiredRoles) {
            if (requiredRole == ProjectRole.VIEWER) {
                return true;
            }
        }
        return false;
    }

    // ── PR-level ────────────────────────────────────────────────────────

    /**
     * Throws ForbiddenException if user is not a member of any project in the
     * organization
     * that owns the repository containing this PR.
     * System admins bypass this check.
     */
    public void requirePRAccess(UUID prId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        if (projectMemberRepo.existsByUserIdAndPullRequestIdAndProjectRoleIn(
                userId,
                prId,
                Arrays.asList(ProjectRole.OWNER, ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER))) {
            return;
        }
        if (organizationMemberRepo.existsByUserIdAndPullRequestProjectOrganization(userId, prId)) {
            return;
        }
        throw new ForbiddenException("You are not allowed to access this pull request.");
    }

    /**
     * Throws ForbiddenException if user does not have at least CONTRIBUTOR role
     * in the project that owns the PR's repository.
     * System admins bypass this check.
     */
    public void requirePRWriteAccess(UUID prId, UUID userId) {
        if (isSystemAdmin(userId)) {
            return;
        }
        if (hasOrganizationAdminAccessToPR(userId, prId)) {
            return;
        }
        if (projectMemberRepo.existsByUserIdAndPullRequestIdAndProjectRoleIn(
                userId,
                prId,
                Arrays.asList(ProjectRole.OWNER, ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR))) {
            return;
        }
        throw new ForbiddenException("You are not allowed to modify this pull request.");
    }

    public void requireRepoAttachedToProject(UUID projectId, UUID repoId) {
        if (!projectRepoAttachmentRepository.existsByProject_IdAndRepo_Id(projectId, repoId)) {
            throw new NotFoundException("Repository " + repoId + " is not linked to project " + projectId);
        }
    }

}
