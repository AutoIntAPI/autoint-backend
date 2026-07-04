package io.autoint.dto.user;

import java.util.Set;

import io.autoint.enums.UserRoleName;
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

    private String displayName;
    private Set<UserRoleName> roles;
}
