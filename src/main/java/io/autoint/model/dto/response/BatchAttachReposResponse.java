package io.autoint.model.dto.response;

import java.util.List;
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
public class BatchAttachReposResponse {

    private List<RepoAttachResultResponse> attached;
    private List<RepoAttachResultResponse> skipped;
    private List<RepoAttachResultResponse> failed;
}
