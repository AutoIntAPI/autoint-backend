package io.autoint.model.dto.response;

import io.autoint.enums.RepoAttachFailureReason;
import io.autoint.enums.RepoAttachStatus;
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
public class RepoAttachResultResponse {

    private UUID repoId;
    private String fullName;
    private RepoAttachStatus status;
    private RepoAttachFailureReason reason;
}
