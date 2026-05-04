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
public class OrganizationDetailResponse {

    private UUID id;
    private String name;
    private String description;
    private int memberCount;
    private int projectCount;
    private List<UUID> projectIds;

    private UUID createdBy;
    private Instant createdAt;
    private Instant updatedAt;
}