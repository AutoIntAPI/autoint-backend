package io.autoint.dto.repo;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class WebhookRefreshResponse {

    private String webhookUrl;
    private String webhookSecret;
}
