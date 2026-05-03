package io.autoint.model.dto.request;

import io.autoint.enums.UserRoleName;
import jakarta.validation.constraints.Email;

import java.util.Set;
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
public class UpdateUserRequest {

    private String firstName;
    private String lastName;
    private Set<UserRoleName> roles;
    // ⚠️ REVIEW LATER: enforce role hierarchy here once roles are finalized, review with auth module
}
