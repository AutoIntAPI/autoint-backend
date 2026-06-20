package io.autoint.dto.repo;

import io.autoint.enums.RepoProvider;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ValidateRepoResponse {

    private boolean valid;
    private boolean installable;
    private String installabilityReason;
    private String validationToken;
    private RepoProvider provider;
    private String name;
    private String fullName;
    private String repositoryUrl;
    private String defaultBranch;
}
