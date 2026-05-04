package io.autoint.model.dto.response;

import io.autoint.enums.UserRoleName;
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
public class UserResponse {

    private UUID id;
    private String email;
    private String firstName;
    private String lastName;
    private Set<UserRoleName> roles;
    private UUID organizationId;
    private String organizationName;
    private String avatarUrl;
    private List<UserProjectRoleResponse> projectRoles;
//    private boolean mfaEnabled;
    private boolean emailVerified;
    private LocalDateTime createdAt;
    private LocalDateTime lastLoginAt;
    private UserPreferencesResponse preferences;
}
