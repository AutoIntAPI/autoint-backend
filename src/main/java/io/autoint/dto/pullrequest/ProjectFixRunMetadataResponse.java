package io.autoint.dto.pullrequest;

import java.time.Instant;
import java.util.UUID;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ProjectFixRunMetadataResponse {
    private UUID id;
    private String status;
    private String downstreamServiceId;
    private UUID analysisRunId;
    private UUID prId;
    private String prNumber;
    private String prTitle;
    private String repositoryName;
    private String repositoryFullName;
    private String targetRepositoryName;
    private String targetRepositoryFullName;
    private String errorCode;
    private String errorMessage;
    private Instant createdAt;
    private Instant startedAt;
    private Instant completedAt;
}
