package io.autoint.model.dto.response;

import java.time.Instant;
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
public class OrganizationMemberSummaryResponse {

    private UUID userId;
    private String email;
    private String fullName;
    private String role;
    private String status;
    private Instant joinedAt;
}