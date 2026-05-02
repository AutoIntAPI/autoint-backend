package io.autoint.model.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;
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
public class ProjectSummaryResponse {

    private UUID id;
    private UUID organizationId;
    private String name;
    private String description;
    private boolean active;
    @JsonProperty("isPublic")
    private boolean isPublic;
    private int memberCount;
    private Instant createdAt;
    private Instant updatedAt;
}