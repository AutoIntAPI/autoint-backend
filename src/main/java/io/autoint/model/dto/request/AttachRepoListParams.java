package io.autoint.model.dto.request;

import java.util.UUID;

import io.autoint.enums.RepoProvider;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AttachRepoListParams {

    @NotNull(message = "projectId cannot be null")
    private UUID projectId;

    private RepoProvider provider = RepoProvider.GITHUB;

    private String query;

    private Integer page = 0;

    private Integer size = 20;
}
