package io.autoint.model.dto.request;

import io.autoint.enums.Severity;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UpdateConnectedRepoRequest {

    // All fields are optional — PATCH semantics

    private Boolean autoAnalyze;

    private Boolean enableAutoMergeBlock;

    private Severity severityThreshold;

    @Min(value = 0, message = "requiredApprovals must be >= 0")
    private Integer requiredApprovals;
}
