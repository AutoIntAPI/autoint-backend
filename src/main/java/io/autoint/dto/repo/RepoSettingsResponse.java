package io.autoint.dto.repo;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class RepoSettingsResponse {

    private boolean enableAutoMergeBlock;
    private String severityThreshold;
    private Integer requiredApprovals;
}
