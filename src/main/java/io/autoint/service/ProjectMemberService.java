package io.autoint.service;

import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.event.ProjectMemberChangedEvent;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.MemberAlreadyInProjectException;
import io.autoint.exception.ProjectMemberNotFoundException;
import io.autoint.exception.ProjectNotFoundException;
import io.autoint.model.dto.request.AddProjectMemberRequest;
import io.autoint.model.dto.request.ProjectMemberListParams;
import io.autoint.model.dto.request.UpdateProjectMemberRoleRequest;
import io.autoint.model.dto.response.ProjectMemberSummaryResponse;
import io.autoint.model.dto.response.ProjectMemberActionResponse;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.ProjectMember;
import io.autoint.model.entity.User;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.ProjectRepository;
import io.autoint.repository.UserRepository;
import io.autoint.security.context.AuthorizationService;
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
    private final UserRepository userRepository;
    private final AuthorizationService authorizationService;
    private final ApplicationEventPublisher eventPublisher;

    public ProjectMemberService(ProjectRepository projectRepository,
                                ProjectMemberRepository projectMemberRepository,
                                UserRepository userRepository,
                                AuthorizationService authorizationService,
                                ApplicationEventPublisher eventPublisher) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.authorizationService = authorizationService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<ProjectMemberSummaryResponse> listMembers(UUID projectId, UUID callerId, ProjectMemberListParams params) {
        assertProjectExists(projectId);
        authorizationService.requireProjectMembership(projectId, callerId);

        return projectMemberRepository.findByProjectId(projectId)
            .stream()
            .filter(m -> params == null || params.getRole() == null || m.getProjectRole() == params.getRole())
            .filter(m -> params == null || params.getStatus() == null || m.getStatus() == params.getStatus())
            .sorted(Comparator.comparing(ProjectMember::getJoinedAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
            .map(this::toMemberListResponse)
            .toList();
    }

    @Transactional
    public ProjectMemberActionResponse addMember(UUID projectId, UUID callerId, AddProjectMemberRequest req) {
        Project project = assertProjectExists(projectId);
        authorizationService.requireProjectRole(projectId, callerId, ProjectRole.PROJECT_ADMIN, ProjectRole.PROJECT_OWNER);

        // member exist just use his username
        // member newer to our system, member need ivitation email to join the project, so we need to find user by email
        // link redirct to current project 

        // create a new user with the provided email, add user to organization, then add user to project with project role and send invitation email to user
        // constraint email should be unique in the system, if email already exist, just add user to organization, add user to project with project role and send invitation email to user

        // username is used to be login credential
        // user add more than one email in his profile, but he should have only 


        // another solution
        // new entity have email and required actions after user receive the email, he can accept the invitation and link his account with the email, if email already exist in the system, just link the invitation with the existing user account, then add user to organization, add user to project with project role and send invitation email to user

        // i can write email of target user i want to add to project and if this user is exist in the system, he will receive an email to notify him that he has been added to the project, if this user is not exist in the system, he will receive an email to notify him that he has been invited to join the project and he need to create an account with the email to join the project 

        // user after get invitation email should click the link in the email to accept the invitation, if user already have an account with the email, he can login and accept the invitation, if user don't have an account with the email, he need to create an account with the email and then accept the invitation, after user accept the invitation, he will be added to the project with the project role
        String normalizedEmail = req.getEmail().trim().toLowerCase();
        User targetUser = userRepository.findByEmail(normalizedEmail)
            .orElseThrow(() -> new io.autoint.exception.UserNotFoundException("User not found by email: " + normalizedEmail));

        if (projectMemberRepository.existsByProjectIdAndUserId(projectId, targetUser.getId())) {
            throw new MemberAlreadyInProjectException("Member is already in the project.");
        }

        if (req.getRole() == ProjectRole.PROJECT_OWNER) {
            throw new ForbiddenActionException("A project can only have one owner. Transfer ownership instead.");
        }

        ProjectMember member = ProjectMember.builder()
            .project(project)
            .userId(targetUser.getId())
            .email(normalizedEmail)
            .fullName(buildFullName(targetUser))
            .projectRole(req.getRole())
            .status(ProjectMemberStatus.INVITED)
            .build();

        ProjectMember saved = projectMemberRepository.save(member);
        // ⚠️ REVIEW LATER: async email invitation strategy is not decided.
        eventPublisher.publishEvent(new ProjectMemberChangedEvent(projectId, saved.getUserId(), ProjectMemberChangedEvent.ChangeType.ADDED));
        return toMemberResponse(saved);
    }

    @Transactional
    public ProjectMemberActionResponse updateMemberRole(UUID projectId,
                                                        UUID callerId,
                                                        UUID targetUserId,
                                                        UpdateProjectMemberRoleRequest req) {
        ProjectMember callerMember = findMember(projectId, callerId);
        authorizationService.requireProjectRole(projectId, callerId, ProjectRole.PROJECT_ADMIN, ProjectRole.PROJECT_OWNER);
        ProjectMember targetMember = findMember(projectId, targetUserId);

        if (req.getRole() == ProjectRole.PROJECT_OWNER) {
            throw new ForbiddenActionException("Cannot promote a member to owner. A project can only have one owner.");
        }

        if (callerId.equals(targetUserId)
            && callerMember.getProjectRole() == ProjectRole.PROJECT_OWNER
            && req.getRole() != ProjectRole.PROJECT_OWNER) {
            throw new ForbiddenActionException("Project owner cannot downgrade their own role.");
        }

        targetMember.setProjectRole(req.getRole());
        ProjectMember saved = projectMemberRepository.save(targetMember);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectMemberChangedEvent(projectId, targetUserId, ProjectMemberChangedEvent.ChangeType.UPDATED));
        return toMemberResponse(saved);
    }

    @Transactional
    public void removeMember(UUID projectId, UUID callerId, UUID targetUserId) {
        authorizationService.requireProjectRole(projectId, callerId, ProjectRole.PROJECT_ADMIN, ProjectRole.PROJECT_OWNER);
        ProjectMember targetMember = findMember(projectId, targetUserId);

        if (targetMember.getProjectRole() == ProjectRole.PROJECT_OWNER) {
            long ownerCount = projectMemberRepository.findByProjectId(projectId)
                .stream()
                .filter(member -> member.getProjectRole() == ProjectRole.PROJECT_OWNER)
                .count();
            if (ownerCount <= 1) {
                throw new ForbiddenActionException("Cannot remove the last project owner.");
            }
        }

        projectMemberRepository.delete(targetMember);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectMemberChangedEvent(projectId, targetUserId, ProjectMemberChangedEvent.ChangeType.REMOVED));
    }

    private Project assertProjectExists(UUID projectId) {
        return projectRepository.findById(projectId)
            .orElseThrow(() -> new ProjectNotFoundException("Project not found: " + projectId));
    }

    private ProjectMember findMember(UUID projectId, UUID userId) {
        return projectMemberRepository.findByProjectIdAndUserId(projectId, userId)
            .orElseThrow(() -> new ProjectMemberNotFoundException(
                "Project member not found for user " + userId + " in project " + projectId));
    }

    private ProjectMemberSummaryResponse toMemberListResponse(ProjectMember member) {
        return ProjectMemberSummaryResponse.builder()
            .userId(member.getUserId())
            .email(member.getEmail())
            .fullName(member.getFullName())
            .projectRole(member.getProjectRole().name())
            .status(member.getStatus().name())
            .joinedAt(member.getJoinedAt())
            .build();
    }

    private ProjectMemberActionResponse toMemberResponse(ProjectMember member) {
        return ProjectMemberActionResponse.builder()
            .memberId(member.getId())
            .projectId(member.getProject().getId())
            .userId(member.getUserId())
            .email(member.getEmail())
            .projectRole(member.getProjectRole().name())
            .status(member.getStatus().name())
            .build();
    }

    private String buildFullName(User user) {
        String firstName = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String lastName = user.getLastName() == null ? "" : user.getLastName().trim();
        String fullName = (firstName + " " + lastName).trim();
        return fullName.isEmpty() ? null : fullName;
    }
}
