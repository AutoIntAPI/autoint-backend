package io.autoint.mapper;

import org.springframework.stereotype.Component;

import io.autoint.dto.repo.RepoDetailResponse;
import io.autoint.dto.repo.RepoSettingsResponse;
import io.autoint.dto.repo.RepoSummaryResponse;
import io.autoint.entity.Repo;

@Component
public class RepoMapper {

    public RepoSummaryResponse toSummary(Repo repo, int totalPrsAnalyzed, int breakingChangesDetected) {
        return RepoSummaryResponse.builder()
                .id(repo.getId())
                .name(repo.getName())
                .provider(repo.getProvider().name())
                .fullName(repo.getFullName())
                .status(repo.getStatus().name())
                .lastAnalyzedAt(repo.getLastAnalyzedAt())
                .totalPRsAnalyzed(totalPrsAnalyzed)
                .breakingChangesDetected(breakingChangesDetected)
                .createdAt(repo.getCreatedAt())
                .build();
    }

    public RepoSettingsResponse toSettings(Repo repo) {
        return RepoSettingsResponse.builder()
                .enableAutoMergeBlock(repo.getSeverityThreshold() != null)
                .severityThreshold(repo.getSeverityThreshold() != null ? repo.getSeverityThreshold().name() : null)
                .requiredApprovals(repo.getRequiredApprovals())
                .build();
    }

    public RepoDetailResponse toDetail(Repo repo, int projectCount, RepoSettingsResponse settings) {
        return RepoDetailResponse.builder()
                .id(repo.getId())
                .name(repo.getName())
                .provider(repo.getProvider().name())
                .fullName(repo.getFullName())
                .repositoryUrl(repo.getRepositoryUrl())
                .defaultBranch(repo.getDefaultBranch())
                .webhookUrl(repo.getWebhookUrl())
                .webhookStatus(repo.getWebhookStatus().name())
                .autoAnalyze(repo.isAutoAnalyze())
                .dependencyCount(0)
                .apiEndpointCount(0)
                .lastAnalyzedAt(repo.getLastAnalyzedAt())
                .projectCount(projectCount)
                .createdAt(repo.getCreatedAt())
                .updatedAt(repo.getUpdatedAt())
                .settings(settings)
                .build();
    }
}
