package io.autoint.dto.repo;

import io.autoint.enums.Severity;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateRepoRequest {

    // All fields are optional — PATCH semantics

    private String defaultBranch;

    private String accessTokenRef;

    private Boolean autoAnalyze;

    private Boolean enableAutoMergeBlock;

    private Severity severityThreshold;

    @Min(value = 0, message = "requiredApprovals must be >= 0")
    private Integer requiredApprovals;

    // if true, transitions a DISCONNECTED repo back to CONNECTED
    private Boolean reconnect;

    // if true, rotates the webhook secret
    private Boolean refreshWebhook;
}