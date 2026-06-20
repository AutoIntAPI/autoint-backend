package io.autoint.dto.repo;

import io.autoint.enums.AvailableRepoSource;
import io.autoint.enums.RepoProvider;
import java.util.UUID;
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
public class AvailableRepoResponse {

    private UUID repoId;
    private String fullName;
    private String name;
    private RepoProvider provider;
    private String repositoryUrl;
    private AvailableRepoSource source;
}
