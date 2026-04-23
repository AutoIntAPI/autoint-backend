package io.autoint.model.dto.response;

import io.autoint.enums.InvitationStatus;
import io.autoint.enums.UserRoleName;
import java.time.LocalDateTime;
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
public class InvitationResponse {

    private UUID id;
    private String email;
    private Set<UserRoleName> roles;
    private String invitedBy;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
    private InvitationStatus status;
}
