package io.autoint.dto.invitation;

import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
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
public class InviteUserRequest {

    @NotBlank
    @Email
    private String email;

    private ProjectRole projectRole;

    private OrganizationMemberRole organizationRole;

    private String customMessage;
}
