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
public class OrganizationSummaryResponse {

    private UUID id;
    private String name;
    private String description;
    private String myRole;
    private int memberCount;
    private int repositoryCount;
    private Instant createdAt;
}