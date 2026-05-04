package io.autoint.model.dto.response;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class RepoSummaryResponse {

    private UUID id;
    private String name;
    private String provider;
    private String fullName;
    private String status;
    private Instant lastAnalyzedAt;
    private int totalPRsAnalyzed;
    private int breakingChangesDetected;
    private Instant createdAt;
}
