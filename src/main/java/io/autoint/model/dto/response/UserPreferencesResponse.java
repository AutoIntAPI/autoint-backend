package io.autoint.model.dto.response;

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
public class UserPreferencesResponse {

    private Theme theme;
    private boolean emailNotifications;
    private boolean slackNotifications;
    private boolean breakingChangeAlerts;
    private boolean weeklyDigest;

    // Slack integration
    private String slackWebhookUrl;
}
