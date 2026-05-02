package io.autoint.model.dto.response;

import java.time.Instant;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class AnalysisStatusResponse {

    private String status;
    private int progress;
    private String currentStep;
    private Instant startedAt;
    private Instant estimatedCompletion;
}
