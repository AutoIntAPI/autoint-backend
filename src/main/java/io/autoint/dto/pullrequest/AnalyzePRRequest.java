package io.autoint.dto.pullrequest;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AnalyzePRRequest {

    // nullable — defaults to false in service
    private Boolean forceReanalyze;
}
