package io.autoint.model.dto.response;

import java.time.Instant;
import java.util.List;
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
public class ProjectMembershipResponse {

    private UUID membershipId;
    private UUID projectId;
    private UUID userId;
    private String projectRole;
    private List<String> permissions;
    private Instant updatedAt;
}