package io.autoint.dto.pullrequest;

import java.time.Instant;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PRApprovalResponse {

    private String message;
    private String approvedBy;
    private Instant approvedAt;
}
