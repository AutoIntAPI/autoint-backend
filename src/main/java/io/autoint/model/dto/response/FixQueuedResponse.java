package io.autoint.model.dto.response;

import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class FixQueuedResponse {

    private String message;
    private UUID fixJobId;
}
