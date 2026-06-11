package io.autoint.model.dto.response;

import io.autoint.enums.AttachableRepoSource;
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
public class AttachableRepoResponse {

    private UUID repoId;
    private String fullName;
    private String name;
    private RepoProvider provider;
    private String repositoryUrl;
    private AttachableRepoSource source;
}
