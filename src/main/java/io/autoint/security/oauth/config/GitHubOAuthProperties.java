package io.autoint.security.oauth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import lombok.Getter;
import lombok.Setter;

@Configuration
@ConfigurationProperties(prefix = "autoint.github-oauth")
@Setter
@Getter
public class GitHubOAuthProperties {

    private String clientId;
    private String clientSecret;
    private String redirectUri;
}
