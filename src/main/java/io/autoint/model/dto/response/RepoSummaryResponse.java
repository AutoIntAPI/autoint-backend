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
public class RepoSummaryResponse {

    private UUID id;
    private String provider;
    private String fullName;
    private String defaultBranch;
    private int projectCount;
    private Instant createdAt;
    private Instant updatedAt;
}