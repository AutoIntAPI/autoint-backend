package io.autoint.dto.integration;

import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class GitHubAppRepoResultResponse {

    private UUID repoId;
    private UUID projectRepoId;
    private String fullName;
    private GitHubAppRepoOutcome outcome;
    private String reason;
}
