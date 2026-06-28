package io.autoint.config;

import java.util.List;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "autoint.slack")
@Getter
@Setter
public class SlackWebhookProperties {

    private List<String> allowedHosts = List.of("hooks.slack.com", "hooks.slack-gov.com");
}
