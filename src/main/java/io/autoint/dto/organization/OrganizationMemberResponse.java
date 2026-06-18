package io.autoint.dto.organization;

import io.autoint.dto.user.UserSummaryResponse;
import java.time.Instant;
import java.util.UUID;

import io.autoint.enums.OrganizationMemberRole;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class OrganizationMemberResponse {

    private UUID id;
    private UserSummaryResponse user;
    private OrganizationMemberRole role;
    private UserSummaryResponse invitedBy;
    private Instant joinedAt;
}
