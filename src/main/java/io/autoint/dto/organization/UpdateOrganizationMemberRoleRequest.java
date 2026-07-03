package io.autoint.dto.organization;

import io.autoint.enums.OrganizationMemberRole;
import jakarta.validation.constraints.AssertTrue;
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
public class UpdateOrganizationMemberRoleRequest {

    @NotNull
    private OrganizationMemberRole role;

    @AssertTrue(message = "OWNER role cannot be assigned manually")
    public boolean isAssignableRole() {
        return role == null || role != OrganizationMemberRole.OWNER;
    }
}
