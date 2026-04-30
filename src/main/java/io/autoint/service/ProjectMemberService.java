package io.autoint.service;

import io.autoint.enums.OrgRole;
import io.autoint.enums.ProjectRole;
import io.autoint.event.ProjectMemberChangedEvent;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.ProjectMemberNotFoundException;
import io.autoint.exception.ProjectNotFoundException;
import io.autoint.model.dto.request.SetProjectMemberRequest;
import io.autoint.model.dto.response.ProjectMemberSummaryResponse;
import io.autoint.model.dto.response.ProjectMemberActionResponse;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.ProjectMember;
import io.autoint.model.entity.User;
import io.autoint.repository.OrganizationMemberRepository;
import io.autoint.repository.ProjectMemberRepository;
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
public class ProjectMemberService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ProjectMemberService(ProjectRepository projectRepository,
                                ProjectMemberRepository projectMemberRepository,
                                OrganizationMemberRepository organizationMemberRepository,
                                UserRepository userRepository,
                                ApplicationEventPublisher eventPublisher) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.organizationMemberRepository = organizationMemberRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<ProjectMemberSummaryResponse> listProjectMembers(UUID projectId, UUID callerId, String roleFilter) {
        Project project = findProject(projectId);
        assertProjectAccessible(project, callerId);

        return projectMemberRepository.findByProjectId(projectId)
            .stream()
            .filter(member -> roleFilter == null || roleFilter.isBlank() || member.getProjectRole().name().equalsIgnoreCase(roleFilter.trim()))
            .sorted(Comparator.comparing(ProjectMember::getJoinedAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
            .map(this::toMemberListResponse)
            .toList();
    }

    @Transactional
    public ProjectMemberActionResponse setProjectMember(UUID projectId,
                                                        UUID callerId,
                                                        UUID targetUserId,
                                                        SetProjectMemberRequest req) {
        Project project = findProject(projectId);
        assertOrgOwnerOrAdminOrProjectAdmin(project, callerId);

        ProjectMember member = projectMemberRepository.findByProjectIdAndUserId(projectId, targetUserId)
            .orElseGet(() -> ProjectMember.builder().project(project).userId(targetUserId).build());

        userRepository.findById(targetUserId).ifPresent(user -> {
            member.setEmail(user.getEmail());
            member.setFullName(buildFullName(user));
        });
        member.setProjectRole(req.getProjectRole());
        member.setPermissions(req.getPermissions() == null ? new ArrayList<>() : new ArrayList<>(req.getPermissions()));

        ProjectMember saved = projectMemberRepository.save(member);
        ProjectMemberChangedEvent.ChangeType changeType = member.getJoinedAt() == null
            ? ProjectMemberChangedEvent.ChangeType.ADDED
            : ProjectMemberChangedEvent.ChangeType.UPDATED;
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectMemberChangedEvent(projectId, targetUserId, changeType));

        return toMemberResponse(saved);
    }

    @Transactional
    public void removeProjectMember(UUID projectId, UUID callerId, UUID targetUserId) {
        Project project = findProject(projectId);
        assertOrgOwnerOrAdminOrProjectAdmin(project, callerId);

        ProjectMember member = projectMemberRepository.findByProjectIdAndUserId(projectId, targetUserId)
            .orElseThrow(() -> new ProjectMemberNotFoundException(
            "Project member not found for user " + targetUserId + " in project " + projectId));
        projectMemberRepository.delete(member);

        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectMemberChangedEvent(
            projectId,
            targetUserId,
            ProjectMemberChangedEvent.ChangeType.REMOVED
        ));
    }

    private Project findProject(UUID projectId) {
        return projectRepository.findById(projectId)
            .orElseThrow(() -> new ProjectNotFoundException("Project not found: " + projectId));
    }

    private void assertProjectAccessible(Project project, UUID userId) {
        boolean hasOrgMember = organizationMemberRepository.existsByOrganizationIdAndUserId(
            project.getOrganization().getId(),
            userId
        );
        boolean hasProjectMember = projectMemberRepository.existsByProjectIdAndUserId(project.getId(), userId);
        if (!hasOrgMember && !hasProjectMember) {
            throw new ForbiddenActionException("You are not allowed to access this project.");
        }
    }

    private void assertOrgOwnerOrAdminOrProjectAdmin(Project project, UUID userId) {
        boolean isOrgAdminOrOwner = organizationMemberRepository.findByOrganizationIdAndUserId(
            project.getOrganization().getId(),
            userId
        )
            .map(m -> m.getRole() == OrgRole.ORG_OWNER || m.getRole() == OrgRole.ORG_ADMIN)
            .orElse(false);

        boolean isProjectAdmin = projectMemberRepository.findByProjectIdAndUserId(project.getId(), userId)
            .map(m -> m.getProjectRole() == ProjectRole.PROJECT_ADMIN)
            .orElse(false);

        if (!isOrgAdminOrOwner && !isProjectAdmin) {
            throw new ForbiddenActionException("Only organization owner/admin or project admin can perform this action.");
        }
    }

    private ProjectMemberSummaryResponse toMemberListResponse(ProjectMember member) {
        return ProjectMemberSummaryResponse.builder()
            .userId(member.getUserId())
            .email(member.getEmail())
            .fullName(member.getFullName())
            .projectRole(member.getProjectRole().name())
            .permissions(member.getPermissions())
            .joinedAt(member.getJoinedAt())
            .build();
    }

    private ProjectMemberActionResponse toMemberResponse(ProjectMember member) {
        return ProjectMemberActionResponse.builder()
            .memberId(member.getId())
            .projectId(member.getProject().getId())
            .userId(member.getUserId())
            .projectRole(member.getProjectRole().name())
            .permissions(member.getPermissions())
            .updatedAt(member.getUpdatedAt())
            .build();
    }

    private String buildFullName(User user) {
        String firstName = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String lastName = user.getLastName() == null ? "" : user.getLastName().trim();
        String fullName = (firstName + " " + lastName).trim();
        return fullName.isEmpty() ? null : fullName;
    }
}