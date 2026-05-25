package io.autoint.model.dto.response;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PullRequestSummaryResponse {

    private UUID id;
    private UUID repositoryId;
    private String repositoryName;
    private String repositoryFullName;
    private int prNumber;
    private String title;
    private String author;
    private String status;
    private String analysisStatus;
    private int breakingChangesCount;
    private String highestSeverity;
    private Instant createdAt;
    private Instant analyzedAt;
}
