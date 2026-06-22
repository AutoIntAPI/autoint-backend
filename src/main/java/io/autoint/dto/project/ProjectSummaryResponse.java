package io.autoint.dto.project;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectSummaryResponse {

    private UUID id;
    private UUID organizationId;
    private String name;
    private String description;
    private boolean active;
    @JsonProperty("isPublic")
    private Boolean publicAccess;
    private List<ProjectMemberSummaryResponse> members;
    private int memberCount;
    private int repoCount;
    private List<UUID> repoIds;
    private String analysisInstructions;
    private String preferredReviewStyle;
    private boolean includeSecurityReview;
    private int maxFixRetries;
    private double minFixConfidenceScore;
    private boolean allowFallbackConfidence;
    private int maxFixAiCalls;
    private boolean scoreFixConfidence;
    private boolean semanticFixReviewEnabled;
    private double semanticFixMinConfidence;
    private Instant createdAt;
    private Instant updatedAt;
}
