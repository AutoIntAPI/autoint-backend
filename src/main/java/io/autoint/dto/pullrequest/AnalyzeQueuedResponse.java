package io.autoint.dto.pullrequest;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class AnalyzeQueuedResponse {

    private String message;
    private UUID analysisJobId;
    // ⚠️ REVIEW LATER: estimatedCompletionTime — estimation logic not yet implemented — uses fixed 5-minute placeholder
    private Instant estimatedCompletionTime;
}
