package io.autoint.dto.invitation;

import io.autoint.enums.InvitationStatus;
import io.autoint.enums.InvitationScope;
import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectRole;
import java.time.LocalDateTime;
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
public class InvitationDetailResponse {

    private UUID id;
    private String email;
    private InvitationScope scope;
    private UUID organizationId;
    private String organizationName;
    private UUID projectId;
    private String projectName;
    private ProjectRole projectRole;
    private OrganizationMemberRole organizationRole;
    private String invitedBy;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
    private InvitationStatus status;
}
