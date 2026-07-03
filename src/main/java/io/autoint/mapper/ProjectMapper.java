package io.autoint.mapper;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import io.autoint.dto.project.ProjectDetailResponse;
import io.autoint.dto.project.ProjectMemberSummaryResponse;
import io.autoint.dto.project.ProjectSummaryResponse;
import io.autoint.entity.Project;
import io.autoint.entity.ProjectMember;
import io.autoint.entity.User;

@Component
public class ProjectMapper {

    public ProjectSummaryResponse toSummary(
            Project project,
            List<ProjectMemberSummaryResponse> members,
            List<UUID> repoIds) {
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

    public ProjectDetailResponse toDetail(
            Project project,
            List<ProjectMemberSummaryResponse> members,
            List<UUID> repoIds) {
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

    public ProjectMemberSummaryResponse toMemberSummary(ProjectMember member) {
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
}
