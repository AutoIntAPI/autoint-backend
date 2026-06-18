package io.autoint.dto.pullrequest;

import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class FixQueuedResponse {

    private String message;
    private UUID fixJobId;
}
