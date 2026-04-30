package io.autoint.model.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ApprovePRRequest {

    // nullable
    private String comment;

    @NotNull(message = "acknowledgeBreakingChanges is required")
    private Boolean acknowledgeBreakingChanges;
}
