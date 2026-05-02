package io.autoint.model.dto.response;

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
