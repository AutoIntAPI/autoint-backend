package io.autoint.dto.pullrequest;

import java.time.Instant;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class GitHubCommentResponse {
    private String author;
    private String authorUrl;
    private String avatarUrl;
    private String body;
    private Instant createdAt;
}
