package io.autoint.model.dto.request;

import io.autoint.enums.RepoProvider;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AttachRepoListParams {

    private RepoProvider provider = RepoProvider.GITHUB;

    private String query;

    private Integer page = 0;

    private Integer size = 20;
}
