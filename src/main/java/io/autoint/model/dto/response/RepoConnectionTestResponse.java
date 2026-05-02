package io.autoint.model.dto.response;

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
