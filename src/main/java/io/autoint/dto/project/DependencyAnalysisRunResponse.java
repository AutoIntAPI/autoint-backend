package io.autoint.dto.project;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class DependencyAnalysisRunResponse {
    private UUID analysisRunId;
    private UUID projectId;
    private String status;
    private Integer progressPercentage;
    private boolean current;
    private Integer repoCount;
    private String errorCode;
    private String errorMessage;
    private Instant startedAt;
    private Instant completedAt;
    private Instant createdAt;
    private Instant updatedAt;
}
