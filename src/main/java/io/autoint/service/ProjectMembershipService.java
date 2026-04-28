package io.autoint.service;

import io.autoint.enums.OrgRole;
import io.autoint.enums.ProjectRole;
import io.autoint.event.ProjectMembershipChangedEvent;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.ProjectMembershipNotFoundException;
import io.autoint.exception.ProjectNotFoundException;
import io.autoint.model.dto.request.SetProjectMemberRequest;
import io.autoint.model.dto.response.ProjectMemberResponse;
import io.autoint.model.dto.response.ProjectMembershipResponse;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.ProjectMembership;
import io.autoint.model.entity.User;
import io.autoint.repository.OrganizationMembershipRepository;
import io.autoint.repository.ProjectMembershipRepository;
import io.autoint.repository.ProjectRepository;
import io.autoint.repository.UserRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectMembershipService {

    private final ProjectRepository projectRepository;
    private final ProjectMembershipRepository projectMembershipRepository;
    private final OrganizationMembershipRepository organizationMembershipRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ProjectMembershipService(ProjectRepository projectRepository,
                                    ProjectMembershipRepository projectMembershipRepository,
                                    OrganizationMembershipRepository organizationMembershipRepository,
                                    UserRepository userRepository,
                                    ApplicationEventPublisher eventPublisher) {
        this.projectRepository = projectRepository;
        this.projectMembershipRepository = projectMembershipRepository;
        this.organizationMembershipRepository = organizationMembershipRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<ProjectMemberResponse> listProjectMembers(UUID projectId, UUID callerId, String roleFilter) {
        Project project = findProject(projectId);
        assertProjectAccessible(project, callerId);

        return projectMembershipRepository.findByProjectId(projectId)
            .stream()
            .filter(member -> roleFilter == null || roleFilter.isBlank() || member.getProjectRole().name().equalsIgnoreCase(roleFilter.trim()))
            .sorted(Comparator.comparing(ProjectMembership::getJoinedAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
            .map(this::toMemberResponse)
            .toList();
    }

    @Transactional
    public ProjectMembershipResponse setProjectMember(UUID projectId,
                                                      UUID callerId,
                                                      UUID targetUserId,
                                                      SetProjectMemberRequest req) {
        Project project = findProject(projectId);
        assertOrgOwnerOrAdminOrProjectAdmin(project, callerId);

        ProjectMembership membership = projectMembershipRepository.findByProjectIdAndUserId(projectId, targetUserId)
            .orElseGet(() -> ProjectMembership.builder().project(project).userId(targetUserId).build());

        userRepository.findById(targetUserId).ifPresent(user -> {
            membership.setEmail(user.getEmail());
            membership.setFullName(buildFullName(user));
        });
        membership.setProjectRole(req.getProjectRole());
        membership.setPermissions(req.getPermissions() == null ? new ArrayList<>() : new ArrayList<>(req.getPermissions()));

        ProjectMembership saved = projectMembershipRepository.save(membership);
        ProjectMembershipChangedEvent.ChangeType changeType = membership.getJoinedAt() == null
            ? ProjectMembershipChangedEvent.ChangeType.ADDED
            : ProjectMembershipChangedEvent.ChangeType.UPDATED;
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectMembershipChangedEvent(projectId, targetUserId, changeType));

        return toMembershipResponse(saved);
    }

    @Transactional
    public void removeProjectMember(UUID projectId, UUID callerId, UUID targetUserId) {
        Project project = findProject(projectId);
        assertOrgOwnerOrAdminOrProjectAdmin(project, callerId);

        ProjectMembership membership = projectMembershipRepository.findByProjectIdAndUserId(projectId, targetUserId)
            .orElseThrow(() -> new ProjectMembershipNotFoundException(
                "Project membership not found for user " + targetUserId + " in project " + projectId));
        projectMembershipRepository.delete(membership);

        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectMembershipChangedEvent(
            projectId,
            targetUserId,
            ProjectMembershipChangedEvent.ChangeType.REMOVED
        ));
    }

    private Project findProject(UUID projectId) {
        return projectRepository.findById(projectId)
            .orElseThrow(() -> new ProjectNotFoundException("Project not found: " + projectId));
    }

    private void assertProjectAccessible(Project project, UUID userId) {
        boolean hasOrgMembership = organizationMembershipRepository.existsByOrganizationIdAndUserId(
            project.getOrganization().getId(),
            userId
        );
        boolean hasProjectMembership = projectMembershipRepository.existsByProjectIdAndUserId(project.getId(), userId);
        if (!hasOrgMembership && !hasProjectMembership) {
            throw new ForbiddenActionException("You are not allowed to access this project.");
        }
    }

    private void assertOrgOwnerOrAdminOrProjectAdmin(Project project, UUID userId) {
        boolean isOrgAdminOrOwner = organizationMembershipRepository.findByOrganizationIdAndUserId(
            project.getOrganization().getId(),
            userId
        )
            .map(m -> m.getRole() == OrgRole.ORG_OWNER || m.getRole() == OrgRole.ORG_ADMIN)
            .orElse(false);

        boolean isProjectAdmin = projectMembershipRepository.findByProjectIdAndUserId(project.getId(), userId)
            .map(m -> m.getProjectRole() == ProjectRole.PROJECT_ADMIN)
            .orElse(false);

        if (!isOrgAdminOrOwner && !isProjectAdmin) {
            throw new ForbiddenActionException("Only organization owner/admin or project admin can perform this action.");
        }
    }

    private ProjectMemberResponse toMemberResponse(ProjectMembership membership) {
        return ProjectMemberResponse.builder()
            .userId(membership.getUserId())
            .email(membership.getEmail())
            .fullName(membership.getFullName())
            .projectRole(membership.getProjectRole().name())
            .permissions(membership.getPermissions())
            .joinedAt(membership.getJoinedAt())
            .build();
    }

    private ProjectMembershipResponse toMembershipResponse(ProjectMembership membership) {
        return ProjectMembershipResponse.builder()
            .membershipId(membership.getId())
            .projectId(membership.getProject().getId())
            .userId(membership.getUserId())
            .projectRole(membership.getProjectRole().name())
            .permissions(membership.getPermissions())
            .updatedAt(membership.getUpdatedAt())
            .build();
    }

    private String buildFullName(User user) {
        String firstName = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String lastName = user.getLastName() == null ? "" : user.getLastName().trim();
        String fullName = (firstName + " " + lastName).trim();
        return fullName.isEmpty() ? null : fullName;
    }
}