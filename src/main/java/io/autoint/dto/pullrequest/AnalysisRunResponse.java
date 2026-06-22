package io.autoint.dto.pullrequest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter @Builder
public class AnalysisRunResponse {
    private UUID id;
    private String status;
    private String trigger;
    private boolean current;
    private String gatewayTaskId;
    private String summary;
    private Double confidence;
    private List<String> suggestedActions;
    private String errorCode;
    private String errorMessage;
    private Instant startedAt;
    private Instant completedAt;
    private Instant createdAt;
}
