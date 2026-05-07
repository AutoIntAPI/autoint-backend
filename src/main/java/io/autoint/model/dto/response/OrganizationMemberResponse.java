package io.autoint.model.dto.response;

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