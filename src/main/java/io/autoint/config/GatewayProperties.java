package io.autoint.config;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@Getter
@Setter
@ConfigurationProperties(prefix = "autoint.gateway")
public class GatewayProperties {
    private String baseUrl = "https://gateway-sfute.ondigitalocean.app";
    private String callbackBaseUrl;
    private Duration connectTimeout = Duration.ofSeconds(5);
    private Duration analysisTimeout = Duration.ofSeconds(30);
    private Duration fixTimeout = Duration.ofSeconds(180);
    private boolean manualWorkflowsEnabled;
}
