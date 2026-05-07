package io.autoint.model.dto.request;


import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.ProjectRole;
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
public class ProjectMemberListParams {

    private ProjectRole role;
    private ProjectMemberStatus status;
}
