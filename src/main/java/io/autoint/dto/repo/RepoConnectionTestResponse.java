package io.autoint.dto.repo;

import java.time.Instant;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class RepoConnectionTestResponse {

    private boolean credentialsValid;
    private boolean webhookReachable;
    private Instant lastWebhookDelivery;
    private List<String> permissions;
}
