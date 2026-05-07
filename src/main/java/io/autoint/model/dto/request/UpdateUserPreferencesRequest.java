package io.autoint.model.dto.request;

import io.autoint.enums.Theme;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateUserPreferencesRequest {

    private Theme theme;
    private Boolean emailNotifications;
    private Boolean slackNotifications;
    private Boolean breakingChangeAlerts;
    private Boolean weeklyDigest;

    // Slack integration
    private String slackWebhookUrl;
}
