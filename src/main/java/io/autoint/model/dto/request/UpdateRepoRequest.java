package io.autoint.model.dto.request;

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
public class UpdateRepoRequest {

    private String defaultBranch;

    // ⚠️ REVIEW LATER: pipeline and aiModel config fields will be added once design is finalized.
    private String accessTokenRef;
}