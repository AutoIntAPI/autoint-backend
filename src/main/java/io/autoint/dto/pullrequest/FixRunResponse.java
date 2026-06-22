package io.autoint.dto.pullrequest;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter @Builder
public class FixRunResponse {
    private UUID id;
    private String gatewayRunId;
    private String downstreamServiceId;
    private String status;
    private String interruptPayload;
    private String generatedPatch;
    private String formattedPatch;
    private String patchExplanation;
    private Double confidence;
    private String validationPayload;
    private String resultPrUrl;
    private Integer resultPrNumber;
    private String errorCode;
    private String errorMessage;
    private Instant createdAt;
    private Instant completedAt;
}
