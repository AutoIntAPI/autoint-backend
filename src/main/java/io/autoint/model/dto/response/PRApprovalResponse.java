package io.autoint.model.dto.response;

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
