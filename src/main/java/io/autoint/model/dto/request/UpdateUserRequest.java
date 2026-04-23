package io.autoint.model.dto.request;

import io.autoint.enums.UserRole;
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
    private UserRole role;
    // ⚠️ REVIEW LATER: enforce role hierarchy here once roles are finalized, review with auth module
}
