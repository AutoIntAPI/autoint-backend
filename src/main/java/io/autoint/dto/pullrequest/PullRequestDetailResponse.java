package io.autoint.dto.pullrequest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PullRequestDetailResponse {

    private UUID id;
    private UUID repositoryId;
    private String repositoryName;
    private String repositoryFullName;
    private int prNumber;
    private String title;
    private String description;
    private String author;
    private String authorUrl;
    private String sourceBranch;
    private String targetBranch;
    private String status;
    private String analysisStatus;
    private boolean isDraft;
    private Instant analysisStartedAt;
    private Instant analysisCompletedAt;
    private List<BreakingChangeResponse> breakingChanges;
    private DependencyImpactResponse dependencyImpact;
    private LLMAnalysisResponse llmAnalysis;
    private List<GitHubCommentResponse> githubComments;
}
