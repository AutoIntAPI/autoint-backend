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
public class ProjectDetailResponse {

    private UUID id;
    private UUID organizationId;
    private String name;
    private String description;
    private boolean active;
    private boolean isPublic;
    private List<ProjectMemberResponse> members;
    private UUID createdBy;
    private Instant createdAt;
    private Instant updatedAt;
}