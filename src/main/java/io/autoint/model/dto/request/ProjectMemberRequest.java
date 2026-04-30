package io.autoint.model.dto.request;

import io.autoint.enums.ProjectRole;
import jakarta.validation.constraints.NotNull;
import java.util.List;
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
public class ProjectMemberRequest {

    @NotNull
    private UUID userId;

    @NotNull
    private ProjectRole projectRole;

    // ⚠️ REVIEW LATER: granular permissions list is not finalized.
    private List<String> permissions;
}