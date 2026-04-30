package io.autoint.model.dto.request;

import io.autoint.enums.RepoProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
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
public class AddRepoToProjectRequest {

    @NotNull
    private RepoProvider provider;

    @NotBlank
    @Pattern(regexp = "^[^/]+/[^/]+$", message = "fullName must follow owner/repo format")
    private String fullName;

    private String defaultBranch;

    // ⚠️ REVIEW LATER: accessTokenRef secret storage strategy is not decided.
    private String accessTokenRef;
}
