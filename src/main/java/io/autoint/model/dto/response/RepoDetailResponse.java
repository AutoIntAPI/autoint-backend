package io.autoint.model.dto.response;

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
    // ⚠️ REVIEW LATER: dependencyCount — dependency scanning not yet implemented, returns 0
    private int dependencyCount;
    // ⚠️ REVIEW LATER: apiEndpointCount — API endpoint scanning not yet implemented, returns 0
    private int apiEndpointCount;
    private Instant lastAnalyzedAt;
    private int projectCount;
    private Instant createdAt;
    private Instant updatedAt;
    private RepoSettingsResponse settings;

    // ⚠️ REVIEW LATER: pipeline and aiModel fields will be added once design is finalized.
}
