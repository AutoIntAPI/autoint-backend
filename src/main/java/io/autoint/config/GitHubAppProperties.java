package io.autoint.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

import lombok.Getter;
import lombok.Setter;

@Configuration
@Setter
@Getter
@ConfigurationProperties(prefix = "autoint.github")
public class GitHubAppProperties {

    private String appId;
    private String appSlug;
    private Resource privateKey;
    private String webhookSecret;
}
