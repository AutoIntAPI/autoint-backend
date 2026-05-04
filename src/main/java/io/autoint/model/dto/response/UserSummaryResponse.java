package io.autoint.model.dto.response;

import io.autoint.enums.UserRoleName;
import io.autoint.enums.UserStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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
public class UserSummaryResponse {

    private UUID id;
    private String email;
    private String firstName;
    private String lastName;
    private Set<UserRoleName> roles;
    private UserStatus status;
    private List<UserProjectRoleResponse> projectRoles;
    private LocalDateTime lastLoginAt;
    private LocalDateTime createdAt;
}
