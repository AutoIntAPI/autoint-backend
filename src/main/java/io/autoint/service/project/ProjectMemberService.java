package io.autoint.service.project;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.dto.project.AddProjectMemberRequest;
import io.autoint.dto.project.ProjectMemberActionResponse;
import io.autoint.dto.project.ProjectMemberListParams;
import io.autoint.dto.project.ProjectMemberSummaryResponse;
import io.autoint.dto.project.UpdateProjectMemberRoleRequest;
import io.autoint.entity.Project;
import io.autoint.entity.ProjectMember;
import io.autoint.entity.User;
import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.event.ProjectMemberChangedEvent;
import io.autoint.exception.ConflictException;
import io.autoint.exception.ForbiddenException;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.project.ProjectMemberRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.repository.user.UserRepository;
import io.autoint.security.context.AuthorizationService;
import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class ProjectMemberService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final AuthorizationService authorizationService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public List<ProjectMemberSummaryResponse> listMembers(UUID projectId, UUID callerId,
            ProjectMemberListParams params) {
        assertProjectExists(projectId);
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.ADMIN,
                ProjectRole.OWNER,
                ProjectRole.CONTRIBUTOR,
                ProjectRole.VIEWER);

        return projectMemberRepository.findByProject_Id(projectId)
                .stream()
                .filter(m -> params == null || params.getRole() == null || m.getProjectRole() == params.getRole())
                .filter(m -> params == null || params.getStatus() == null || m.getStatus() == params.getStatus())
                .sorted(Comparator
                        .comparing(ProjectMember::getJoinedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                        .reversed())
                .map(this::toMemberListResponse)
                .toList();
    }

    @Transactional
    public ProjectMemberActionResponse addMember(UUID projectId, UUID callerId, AddProjectMemberRequest req) {
        Project project = assertProjectExists(projectId);
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.ADMIN,
                ProjectRole.OWNER);

        String normalizedEmail = req.getEmail().trim().toLowerCase();
        User targetUser = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new io.autoint.exception.NotFoundException(
                        "User not found by email: " + normalizedEmail));

        if (projectMemberRepository.existsByProject_IdAndUser_Id(projectId, targetUser.getId())) {
            throw new ConflictException("Member is already in the project.");
        }

        if (req.getRole() == ProjectRole.OWNER) {
            throw new ForbiddenException("A project can only have one owner. Transfer ownership instead.");
        }

        ProjectMember member = ProjectMember.builder()
                .project(project)
                .user(targetUser)
                .projectRole(req.getRole())
                .status(ProjectMemberStatus.INVITED)
                .build();

        ProjectMember saved = projectMemberRepository.save(member);
        // ⚠️ REVIEW LATER: async email invitation strategy is not decided.
        eventPublisher.publishEvent(new ProjectMemberChangedEvent(projectId, saved.getUser().getId(),
                ProjectMemberChangedEvent.ChangeType.ADDED));
        return toMemberResponse(saved);
    }

    @Transactional
    public ProjectMemberActionResponse updateMemberRole(UUID projectId,
            UUID callerId,
            UUID targetUserId,
            UpdateProjectMemberRoleRequest req) {
        ProjectMember callerMember = findMember(projectId, callerId);
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.ADMIN,
                ProjectRole.OWNER);
        ProjectMember targetMember = findMember(projectId, targetUserId);

        if (req.getRole() == ProjectRole.OWNER) {
            throw new ForbiddenException("Cannot promote a member to owner. A project can only have one owner.");
        }

        if (callerId.equals(targetUserId)
                && callerMember.getProjectRole() == ProjectRole.OWNER
                && req.getRole() != ProjectRole.OWNER) {
            throw new ForbiddenException("Project owner cannot downgrade their own role.");
        }

        targetMember.setProjectRole(req.getRole());
        ProjectMember saved = projectMemberRepository.save(targetMember);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for
        // future integrations.
        eventPublisher.publishEvent(
                new ProjectMemberChangedEvent(projectId, targetUserId, ProjectMemberChangedEvent.ChangeType.UPDATED));
        return toMemberResponse(saved);
    }

    @Transactional
    public void removeMember(UUID projectId, UUID callerId, UUID targetUserId) {
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.ADMIN,
                ProjectRole.OWNER);
        ProjectMember targetMember = findMember(projectId, targetUserId);

        if (targetMember.getProjectRole() == ProjectRole.OWNER) {
            throw new ForbiddenException("Project owner cannot be removed. Transfer ownership before removing.");
        }

        projectMemberRepository.delete(targetMember);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for
        // future integrations.
        eventPublisher.publishEvent(
                new ProjectMemberChangedEvent(projectId, targetUserId, ProjectMemberChangedEvent.ChangeType.REMOVED));
    }

    private Project assertProjectExists(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
    }

    private ProjectMember findMember(UUID projectId, UUID userId) {
        return projectMemberRepository.findByProject_IdAndUser_Id(projectId, userId)
                .orElseThrow(() -> new NotFoundException(
                        "Project member not found for user " + userId + " in project " + projectId));
    }

    private ProjectMemberSummaryResponse toMemberListResponse(ProjectMember member) {
        User user = member.getUser();
        return ProjectMemberSummaryResponse.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(user.getDisplayName())
                .avatarUrl(user.getAvatarUrl())
                .projectRole(member.getProjectRole().name())
                .status(member.getStatus().name())
                .joinedAt(member.getJoinedAt())
                .build();
    }

    private ProjectMemberActionResponse toMemberResponse(ProjectMember member) {
        return ProjectMemberActionResponse.builder()
                .memberId(member.getId())
                .projectId(member.getProject().getId())
                .userId(member.getUser().getId())
                .projectRole(member.getProjectRole().name())
                .status(member.getStatus().name())
                .build();
    }
}
