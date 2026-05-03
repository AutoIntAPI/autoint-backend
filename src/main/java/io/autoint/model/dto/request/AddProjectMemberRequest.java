package io.autoint.model.dto.request;

import io.autoint.enums.ProjectRole;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
public class AddProjectMemberRequest {

    @NotBlank
    @Email
    private String email;

    @NotNull
    private ProjectRole role;

    @AssertTrue(message = "role must be PROJECT_ADMIN, CONTRIBUTOR, or VIEWER")
    public boolean isAssignableRole() {
        return role == null || role != ProjectRole.PROJECT_OWNER;
    }
}
