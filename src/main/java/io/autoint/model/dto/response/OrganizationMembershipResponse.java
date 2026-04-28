package io.autoint.model.dto.response;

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
public class OrganizationMembershipResponse {

    private UUID membershipId;
    private UUID organizationId;
    private UUID userId;
    private String email;
    private String role;
    private String status;
}