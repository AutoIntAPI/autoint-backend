package io.autoint.model.dto.request;

import java.time.Instant;
import java.util.UUID;

import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import io.autoint.enums.Severity;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PRListParams {
    
    @NotNull(message = "projectId cannot be null")
    private UUID projectId;

    private UUID repositoryId;

    private PRStatus status;

    private AnalysisStatus analysisStatus;

    private Boolean hasBreakingChanges;

    private Severity severity;

    private String author;

    private Instant dateFrom;

    private Instant dateTo;

    // Allowed values: createdAt, updatedAt, prNumber
    private String sortBy;

    // Allowed values: asc, desc — defaults to desc in service
    private String sortOrder;
}
