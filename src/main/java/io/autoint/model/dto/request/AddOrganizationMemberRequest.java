package io.autoint.model.dto.request;

import io.autoint.enums.OrgRole;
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
public class AddOrganizationMemberRequest {

    @NotBlank
    @Email
    private String email;

    @NotNull
    private OrgRole role;

    @AssertTrue(message = "role must be ORG_ADMIN, DEVELOPER, or VIEWER")
    public boolean isAssignableRole() {
        return role == null || role != OrgRole.ORG_OWNER;
    }
}