package io.autoint.model.dto.response;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class WebhookRefreshResponse {

    private String webhookUrl;
    private String webhookSecret;
}
