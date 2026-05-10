package io.autoint.model.dto.request;

import io.autoint.enums.OrganizationMemberRole;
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
public class AddOrUpdateOrganizationMemberRequest {

    @NotBlank
    @Email
    private String email;

    @NotNull
    private OrganizationMemberRole role;

    @AssertTrue(message = "OWNER role cannot be assigned manually")
    public boolean isAssignableRole() {
        return role == null || role != OrganizationMemberRole.OWNER;
    }
}
