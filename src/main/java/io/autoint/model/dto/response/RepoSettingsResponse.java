package io.autoint.model.dto.response;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class RepoSettingsResponse {

    private boolean enableAutoMergeBlock;
    private String severityThreshold;
    private Integer requiredApprovals;
}
