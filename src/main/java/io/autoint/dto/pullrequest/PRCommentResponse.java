package io.autoint.dto.pullrequest;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PRCommentResponse {

    private UUID commentId;
    private String content;
    private UUID authorId;
    private Instant createdAt;
}
