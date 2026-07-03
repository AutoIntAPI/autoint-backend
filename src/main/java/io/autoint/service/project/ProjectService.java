package io.autoint.service.project;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.dto.project.CreateProjectRequest;
import io.autoint.dto.project.DeleteProjectRequest;
import io.autoint.dto.project.ProjectDetailResponse;
import io.autoint.dto.project.ProjectListParams;
import io.autoint.dto.project.ProjectMemberRequest;
import io.autoint.dto.project.ProjectMemberSummaryResponse;
import io.autoint.dto.project.ProjectSummaryResponse;
import io.autoint.dto.project.UpdateProjectRequest;
import io.autoint.entity.Organization;
import io.autoint.entity.Project;
import io.autoint.entity.ProjectMember;
import io.autoint.entity.User;
import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.event.ProjectCreatedEvent;
import io.autoint.event.ProjectDeletedEvent;
import io.autoint.event.ProjectUpdatedEvent;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.project.ProjectMemberRepository;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.organization.OrganizationService;
import io.autoint.service.user.UserService;
import io.autoint.util.SlugUtils;
import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final OrganizationService organizationService;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserService userService;
    private final ApplicationEventPublisher eventPublisher;
    private final AuthorizationService authorizationService;
    private final ProjectRepoAttachmentRepository projectRepoAttachmentRepository;

    @Transactional(readOnly = true)
    public List<ProjectSummaryResponse> listProjects(UUID organizationId, UUID callerId, ProjectListParams params) {
        boolean isOrganizationMember = authorizationService.isOrganizationMember(callerId, organizationId);
        if (!isOrganizationMember && !authorizationService.hasProjectAccessInOrganization(callerId, organizationId)) {
            authorizationService.requireRole(
                callerId,
                organizationId,
                OrganizationMemberRole.OWNER,
                OrganizationMemberRole.ADMIN,
                OrganizationMemberRole.MEMBER);
        }

        return projectRepository.findByOrganizationId(organizationId)
                .stream()
                .filter(project -> isOrganizationMember
                        || projectMemberRepository.existsByProject_IdAndUser_Id(project.getId(), callerId))
                .filter(project -> matchesSearch(project, params))
                .filter(project -> params == null || params.getActive() == null || project.isActive() == params.getActive())
                .sorted(buildComparator(params))
                .map(this::toSummary)
                .toList();
    }

    @Transactional
    public ProjectDetailResponse createProject(UUID organizationId, UUID callerId, CreateProjectRequest req) {
        Organization organization = organizationService.findOrganization(organizationId);
        authorizationService.requireRole(
                callerId,
                organizationId,
                OrganizationMemberRole.OWNER,
                OrganizationMemberRole.ADMIN);

        String name = req.getName().trim();
        String slug = SlugUtils.generateSlug(name);
        checkProjectSlugUnique(organizationId, slug);

        Project project = Project.builder()
                .organization(organization)
                .name(name)
                .slug(slug)
                .description(trimToNull(req.getDescription()))
                .isPublic(Boolean.TRUE.equals(req.getIsPublic()))
                .analysisInstructions(trimToNull(req.getAnalysisInstructions()))
                .preferredReviewStyle(trimToNull(req.getPreferredReviewStyle()))
                .includeSecurityReview(req.getIncludeSecurityReview() == null
                        || Boolean.TRUE.equals(req.getIncludeSecurityReview()))
                .maxFixRetries(req.getMaxFixRetries() == null ? 3 : req.getMaxFixRetries())
                .minFixConfidenceScore(req.getMinFixConfidenceScore() == null ? 0.6 : req.getMinFixConfidenceScore())
                .allowFallbackConfidence(Boolean.TRUE.equals(req.getAllowFallbackConfidence()))
                .maxFixAiCalls(req.getMaxFixAiCalls() == null ? 3 : req.getMaxFixAiCalls())
                .scoreFixConfidence(Boolean.TRUE.equals(req.getScoreFixConfidence()))
                .semanticFixReviewEnabled(Boolean.TRUE.equals(req.getSemanticFixReviewEnabled()))
                .semanticFixMinConfidence(req.getSemanticFixMinConfidence() == null ? 0.7 : req.getSemanticFixMinConfidence())
                .build();

        Project saved = projectRepository.save(project);

        User caller = userService.findUserById(callerId);
        ProjectMember ownerMember = ProjectMember.builder()
                .project(saved)
                .user(caller)
                .projectRole(ProjectRole.OWNER)
                .status(ProjectMemberStatus.ACTIVE)
                .build();
        projectMemberRepository.save(ownerMember);

        // TODO: others new members
        // add members if provided (members with existing user accounts will be added, others will be ignored)
        if (req.getMembers() != null && !req.getMembers().isEmpty()) {
            req.getMembers().forEach(memberReq -> upsertMember(saved, memberReq));
        }

        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectCreatedEvent(saved.getId(), null, organizationId, callerId));
        return toDetail(saved);
    }

    @Transactional(readOnly = true)
    public ProjectDetailResponse getProject(UUID projectId, UUID callerId) {
        Project project = findProject(projectId);

        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN,
                ProjectRole.CONTRIBUTOR,
                ProjectRole.VIEWER);

        return toDetail(project);
    }

    @Transactional
    public ProjectDetailResponse updateProject(UUID projectId, UUID callerId, UpdateProjectRequest req) {
        Project project = findProject(projectId);

        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN);

        if (req.getName() != null) {
            String newName = req.getName().trim();
            String newSlug = SlugUtils.generateSlug(newName);
            
            if (!newSlug.equals(project.getSlug())) {
                checkProjectSlugUnique(project.getOrganization().getId(), newSlug);
            }
            
            project.setName(newName);
            project.setSlug(newSlug);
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
        if (req.getAnalysisInstructions() != null) {
            project.setAnalysisInstructions(trimToNull(req.getAnalysisInstructions()));
        }
        if (req.getPreferredReviewStyle() != null) {
            project.setPreferredReviewStyle(trimToNull(req.getPreferredReviewStyle()));
        }
        if (req.getIncludeSecurityReview() != null) {
            project.setIncludeSecurityReview(req.getIncludeSecurityReview());
        }
        if (req.getMaxFixRetries() != null) project.setMaxFixRetries(req.getMaxFixRetries());
        if (req.getMinFixConfidenceScore() != null) project.setMinFixConfidenceScore(req.getMinFixConfidenceScore());
        if (req.getAllowFallbackConfidence() != null) project.setAllowFallbackConfidence(req.getAllowFallbackConfidence());
        if (req.getMaxFixAiCalls() != null) project.setMaxFixAiCalls(req.getMaxFixAiCalls());
        if (req.getScoreFixConfidence() != null) project.setScoreFixConfidence(req.getScoreFixConfidence());
        if (req.getSemanticFixReviewEnabled() != null) project.setSemanticFixReviewEnabled(req.getSemanticFixReviewEnabled());
        if (req.getSemanticFixMinConfidence() != null) project.setSemanticFixMinConfidence(req.getSemanticFixMinConfidence());

        Project updated = projectRepository.save(project);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectUpdatedEvent(updated.getId(), callerId));
        return toDetail(updated);
    }

    @Transactional
    public void deleteProject(UUID projectId, UUID callerId, DeleteProjectRequest req) {
        Project project = findProject(projectId);

        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER);

        if (!project.getName().equals(req.getConfirmProjectName().trim())) {
            throw new BadRequestException("Project name confirmation does not match.");
        }

        UUID orgId = project.getOrganization().getId();
        projectRepository.delete(project);

        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new ProjectDeletedEvent(projectId, null, orgId, callerId, trimToNull(req.getReason())));
        // ⚠️ REVIEW LATER: archive_project_artifacts and remove_project_webhooks async side effects are not implemented.
    }

    private void upsertMember(Project project, ProjectMemberRequest memberReq) {
        User user = userService.findUserById(memberReq.getUserId());
        ProjectMember member = projectMemberRepository.findByProject_IdAndUser_Id(project.getId(), memberReq.getUserId())
                .orElseGet(() -> ProjectMember.builder().project(project).user(user).build());

        member.setProjectRole(memberReq.getProjectRole());
        projectMemberRepository.save(member);
    }

    public Project findProject(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
    }

    private ProjectSummaryResponse toSummary(Project project) {
        List<ProjectMember> rawMembers = projectMemberRepository.findByProject_Id(project.getId());
        List<ProjectMemberSummaryResponse> members = rawMembers.stream()
                .map(this::toMemberSummary)
                .toList();
        List<UUID> repoIds = projectRepoAttachmentRepository.findReposByProjectId(project.getId())
                .stream()
                .map(r -> r.getId())
                .toList();
        return ProjectSummaryResponse.builder()
                .id(project.getId())
                .organizationId(project.getOrganization().getId())
                .name(project.getName())
                .description(project.getDescription())
                .active(project.isActive())
                .publicAccess(project.isPublic())
                .members(members)
                .memberCount(members.size())
                .repoCount(repoIds.size())
                .repoIds(repoIds)
                .analysisInstructions(project.getAnalysisInstructions())
                .preferredReviewStyle(project.getPreferredReviewStyle())
                .includeSecurityReview(project.isIncludeSecurityReview())
                .maxFixRetries(project.getMaxFixRetries())
                .minFixConfidenceScore(project.getMinFixConfidenceScore())
                .allowFallbackConfidence(project.isAllowFallbackConfidence())
                .maxFixAiCalls(project.getMaxFixAiCalls())
                .scoreFixConfidence(project.isScoreFixConfidence())
                .semanticFixReviewEnabled(project.isSemanticFixReviewEnabled())
                .semanticFixMinConfidence(project.getSemanticFixMinConfidence())
                .createdAt(project.getCreatedAt())
                .updatedAt(project.getUpdatedAt())
                .build();
    }

    private ProjectDetailResponse toDetail(Project project) {
        List<ProjectMember> rawMembers = projectMemberRepository.findByProject_Id(project.getId());
        List<ProjectMemberSummaryResponse> members = rawMembers.stream()
                .map(this::toMemberSummary)
                .toList();
        List<UUID> repoIds = projectRepoAttachmentRepository.findReposByProjectId(project.getId())
                .stream()
                .map(r -> r.getId())
                .toList();
        return ProjectDetailResponse.builder()
                .id(project.getId())
                .organizationId(project.getOrganization().getId())
                .name(project.getName())
                .description(project.getDescription())
                .active(project.isActive())
                .publicAccess(project.isPublic())
                .members(members)
                .memberCount(members.size())
                .repoCount(repoIds.size())
                .repoIds(repoIds)
                .analysisInstructions(project.getAnalysisInstructions())
                .preferredReviewStyle(project.getPreferredReviewStyle())
                .includeSecurityReview(project.isIncludeSecurityReview())
                .maxFixRetries(project.getMaxFixRetries())
                .minFixConfidenceScore(project.getMinFixConfidenceScore())
                .allowFallbackConfidence(project.isAllowFallbackConfidence())
                .maxFixAiCalls(project.getMaxFixAiCalls())
                .scoreFixConfidence(project.isScoreFixConfidence())
                .semanticFixReviewEnabled(project.isSemanticFixReviewEnabled())
                .semanticFixMinConfidence(project.getSemanticFixMinConfidence())
                .createdAt(project.getCreatedAt())
                .updatedAt(project.getUpdatedAt())
                .build();
    }

    private ProjectMemberSummaryResponse toMemberSummary(ProjectMember member) {
        User user = member.getUser();
        String displayName = user.getDisplayName() == null ? "" : user.getDisplayName().trim();
        return ProjectMemberSummaryResponse.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(displayName.isEmpty() ? null : displayName)
                .avatarUrl(user.getAvatarUrl())
                .projectRole(member.getProjectRole().name())
                .joinedAt(member.getJoinedAt())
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

    public void checkProjectSlugUnique(UUID organizationId, String slug) {
        if (slug == null || slug.isEmpty()) return;
        boolean exists = projectRepository.findByOrganizationId(organizationId).stream()
                .map(Project::getSlug)
                .anyMatch(slug::equals);
        if (exists) {
            throw new BadRequestException("A project with this name already exists in this organization.");
        }
    }
}
