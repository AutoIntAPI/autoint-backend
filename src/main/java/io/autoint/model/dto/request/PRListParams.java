package io.autoint.model.dto.request;

import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import io.autoint.enums.Severity;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PRListParams {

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
