package io.autoint.model.dto.request;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class DisconnectRepoRequest {

    // nullable — defaults to false in service
    private Boolean deleteAnalysisHistory;
}
