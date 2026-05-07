package io.autoint.model.dto.request;

import io.autoint.enums.OrganizationMemberRole;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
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

    @Email
    private String email;

    private String username;

    @NotNull
    private OrganizationMemberRole role;

    @AssertTrue(message = "Either email or username must be provided")
    public boolean isIdentifierProvided() {
        return (email != null && !email.isBlank()) || (username != null && !username.isBlank());
    }

    @AssertTrue(message = "OWNER role cannot be assigned manually")
    public boolean isAssignableRole() {
        return role == null || role != OrganizationMemberRole.OWNER;
    }
}
