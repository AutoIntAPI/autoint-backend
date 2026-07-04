package io.autoint.dto.repo;

import java.time.Instant;
import java.util.UUID;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class RepoDetailResponse {

    private UUID id;
    private String name;
    private String provider;
    private String fullName;
    private String repositoryUrl;
    private String defaultBranch;
    private String webhookUrl;
    private String webhookStatus;
    private boolean autoAnalyze;
    private int dependencyCount;
    private int apiEndpointCount;
    private Instant lastAnalyzedAt;
    private int projectCount;
    private Instant createdAt;
    private Instant updatedAt;
    private RepoSettingsResponse settings;

}
