package io.autoint.service;

import io.autoint.enums.OrgRole;
import io.autoint.enums.ProjectRole;
import io.autoint.event.ProjectCreatedEvent;
import io.autoint.event.ProjectDeletedEvent;
import io.autoint.event.ProjectUpdatedEvent;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.NameMismatchException;
import io.autoint.exception.OrganizationNotFoundException;
import io.autoint.exception.ProjectNotFoundException;
import io.autoint.model.dto.request.CreateProjectRequest;
import io.autoint.model.dto.request.DeleteProjectRequest;
import io.autoint.model.dto.request.ProjectListParams;
import io.autoint.model.dto.request.ProjectMemberRequest;
import io.autoint.model.dto.request.UpdateProjectRequest;
import io.autoint.model.dto.response.ProjectDetailResponse;
import io.autoint.model.dto.response.ProjectMemberResponse;
import io.autoint.model.dto.response.ProjectSummaryResponse;
import io.autoint.model.entity.Organization;
import io.autoint.model.entity.OrganizationMembership;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.ProjectMembership;
import io.autoint.model.entity.User;
import io.autoint.repository.OrganizationMembershipRepository;
import io.autoint.repository.OrganizationRepository;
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
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final OrganizationRepository organizationRepository;
    private final ProjectMembershipRepository projectMembershipRepository;
    private final OrganizationMembershipRepository organizationMembershipRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ProjectService(ProjectRepository projectRepository,
                          OrganizationRepository organizationRepository,
                          ProjectMembershipRepository projectMembershipRepository,
                          OrganizationMembershipRepository organizationMembershipRepository,
                          UserRepository userRepository,
                          ApplicationEventPublisher eventPublisher) {
        this.projectRepository = projectRepository;
        this.organizationRepository = organizationRepository;
        this.projectMembershipRepository = projectMembershipRepository;
        this.organizationMembershipRepository = organizationMembershipRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<ProjectSummaryResponse> listProjects(UUID organizationId, UUID callerId, ProjectListParams params) {
        assertOrgMember(organizationId, callerId);

        return projectRepository.findByOrganizationId(organizationId)
                .stream()
                .filter(project -> matchesSearch(project, params))
            .filter(project -> params == null || params.getActive() == null || project.isActive() == params.getActive())
                .sorted(buildComparator(params))
                .map(this::toSummary)
                .toList();
    }

    @Transactional
    public ProjectDetailResponse createProject(UUID organizationId, UUID callerId, CreateProjectRequest req) {
        Organization organization = findOrganization(organizationId);
        assertOrgAdminOrOwner(organizationId, callerId);

        Project project = Project.builder()
                .organization(organization)
                .name(req.getName().trim())
                .description(trimToNull(req.getDescription()))
            .isPublic(Boolean.TRUE.equals(req.getIsPublic()))
                .createdBy(callerId)
                .build();

        Project saved = projectRepository.save(project);

        if (req.getMembers() != null && !req.getMembers().isEmpty()) {
            req.getMembers().forEach(memberReq -> upsertMembership(saved, memberReq));
        }

        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectCreatedEvent(saved.getId(), null, organizationId, callerId));
        return toDetail(saved);
    }

    @Transactional(readOnly = true)
    public ProjectDetailResponse getProject(UUID projectId, UUID callerId) {
        Project project = findProject(projectId);
        if (!project.isPublic()) {
            assertProjectAccessible(project, callerId);
        }
        // ⚠️ REVIEW LATER: define full public project access rules with auth module.
        return toDetail(project);
    }

    @Transactional
    public ProjectDetailResponse updateProject(UUID projectId, UUID callerId, UpdateProjectRequest req) {
        Project project = findProject(projectId);
        assertOrgOwnerOrAdminOrProjectAdmin(project, callerId);

        if (req.getName() != null) {
            project.setName(req.getName().trim());
        }
        if (req.getDescription() != null) {
            project.setDescription(trimToNull(req.getDescription()));
        }
        if (req.getActive() != null) {
            project.setActive(req.getActive());
        }
        if (req.getIsPublic() != null) {
            project.setPublic(req.getIsPublic());
        }

        Project updated = projectRepository.save(project);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectUpdatedEvent(updated.getId(), callerId));
        return toDetail(updated);
    }

    @Transactional
    public void deleteProject(UUID projectId, UUID callerId, DeleteProjectRequest req) {
        Project project = findProject(projectId);
        assertOrgAdminOrOwner(project.getOrganization().getId(), callerId);

        if (!project.getName().equals(req.getConfirmProjectName().trim())) {
            throw new NameMismatchException("Project name confirmation does not match.");
        }

        UUID orgId = project.getOrganization().getId();
        projectRepository.delete(project);

        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectDeletedEvent(projectId, null, orgId, callerId, trimToNull(req.getReason())));
        // ⚠️ REVIEW LATER: archive_project_artifacts and remove_project_webhooks async side effects are not implemented.
    }

    private void upsertMembership(Project project, ProjectMemberRequest memberReq) {
        ProjectMembership membership = projectMembershipRepository.findByProjectIdAndUserId(project.getId(), memberReq.getUserId())
                .orElseGet(() -> ProjectMembership.builder().project(project).userId(memberReq.getUserId()).build());

        userRepository.findById(memberReq.getUserId()).ifPresent(user -> {
            membership.setEmail(user.getEmail());
            membership.setFullName(buildFullName(user));
        });
        membership.setProjectRole(memberReq.getProjectRole());
        membership.setPermissions(memberReq.getPermissions() == null ? new ArrayList<>() : new ArrayList<>(memberReq.getPermissions()));
        projectMembershipRepository.save(membership);
    }

    private Organization findOrganization(UUID organizationId) {
        return organizationRepository.findById(organizationId)
                .orElseThrow(() -> new OrganizationNotFoundException("Organization not found: " + organizationId));
    }

    private Project findProject(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found: " + projectId));
    }

    private void assertOrgMember(UUID orgId, UUID userId) {
        if (!organizationMembershipRepository.existsByOrganizationIdAndUserId(orgId, userId)) {
            throw new ForbiddenActionException("You are not a member of this organization.");
        }
    }

    private OrganizationMembership assertOrgAdminOrOwner(UUID orgId, UUID userId) {
        OrganizationMembership membership = organizationMembershipRepository.findByOrganizationIdAndUserId(orgId, userId)
                .orElseThrow(() -> new ForbiddenActionException("You are not a member of this organization."));
        if (membership.getRole() != OrgRole.ORG_OWNER && membership.getRole() != OrgRole.ORG_ADMIN) {
            throw new ForbiddenActionException("Only organization owner or admin can perform this action.");
        }
        return membership;
    }

    private void assertOrgOwnerOrAdminOrProjectAdmin(Project project, UUID userId) {
        boolean isOrgAdminOrOwner = organizationMembershipRepository.findByOrganizationIdAndUserId(project.getOrganization().getId(), userId)
                .map(m -> m.getRole() == OrgRole.ORG_OWNER || m.getRole() == OrgRole.ORG_ADMIN)
                .orElse(false);

        boolean isProjectAdmin = projectMembershipRepository.findByProjectIdAndUserId(project.getId(), userId)
                .map(m -> m.getProjectRole() == ProjectRole.PROJECT_ADMIN)
                .orElse(false);

        if (!isOrgAdminOrOwner && !isProjectAdmin) {
            throw new ForbiddenActionException("Only organization owner/admin or project admin can perform this action.");
        }
    }

    private void assertProjectAccessible(Project project, UUID userId) {
        boolean hasOrgMembership = organizationMembershipRepository.existsByOrganizationIdAndUserId(project.getOrganization().getId(), userId);
        boolean hasProjectMembership = projectMembershipRepository.existsByProjectIdAndUserId(project.getId(), userId);
        if (!hasOrgMembership && !hasProjectMembership) {
            throw new ForbiddenActionException("You are not allowed to access this project.");
        }
    }

    private ProjectSummaryResponse toSummary(Project project) {
        int memberCount = projectMembershipRepository.findByProjectId(project.getId()).size();
        return ProjectSummaryResponse.builder()
                .id(project.getId())
                .organizationId(project.getOrganization().getId())
                .name(project.getName())
                .description(project.getDescription())
            .active(project.isActive())
            .isPublic(project.isPublic())
                .memberCount(memberCount)
                .createdAt(project.getCreatedAt())
                .updatedAt(project.getUpdatedAt())
                .build();
    }

    private ProjectDetailResponse toDetail(Project project) {
        List<ProjectMemberResponse> members = projectMembershipRepository.findByProjectId(project.getId())
                .stream()
                .map(this::toMemberResponse)
                .toList();

        return ProjectDetailResponse.builder()
                .id(project.getId())
                .organizationId(project.getOrganization().getId())
                .name(project.getName())
                .description(project.getDescription())
            .active(project.isActive())
            .isPublic(project.isPublic())
                .members(members)
                .createdBy(project.getCreatedBy())
                .createdAt(project.getCreatedAt())
                .updatedAt(project.getUpdatedAt())
                .build();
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

    private boolean matchesSearch(Project project, ProjectListParams params) {
        if (params == null || params.getSearch() == null || params.getSearch().isBlank()) {
            return true;
        }
        String keyword = params.getSearch().trim().toLowerCase();
        String name = project.getName() == null ? "" : project.getName().toLowerCase();
        return name.contains(keyword);
    }

    // Sorting is fixed: always order by creation date descending.
    private Comparator<Project> buildComparator(ProjectListParams params) {
        return Comparator.comparing(Project::getCreatedAt,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .reversed();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String buildFullName(User user) {
        String firstName = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String lastName = user.getLastName() == null ? "" : user.getLastName().trim();
        String fullName = (firstName + " " + lastName).trim();
        return fullName.isEmpty() ? null : fullName;
    }
}