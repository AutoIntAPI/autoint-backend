package io.autoint.model.dto.response;

import io.autoint.enums.ProjectRole;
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
public class UserProjectRoleResponse {

    private UUID projectId;
    private String projectName;
    private UUID organizationId;
    private ProjectRole projectRole;
}
