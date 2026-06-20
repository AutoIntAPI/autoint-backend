package io.autoint.dto.integration;

import io.autoint.dto.repo.ConnectRepoResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class GitHubAppInstallResponse {

    private UUID installationId;
    private Long githubInstallationId;
    private String accountLogin;
    private String accountType;
    private Instant installedAt;
    private List<ConnectRepoResponse> connectedRepos;
    private List<GitHubAppRepoResultResponse> repoResults;
}
