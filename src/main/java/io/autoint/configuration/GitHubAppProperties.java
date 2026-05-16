package io.autoint.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

@Configuration
@ConfigurationProperties(prefix = "autoint.github")
public class GitHubAppProperties {

    private String appId;
    private String appSlug;
    private Resource privateKey;
    private String webhookSecret;

    public String getAppId() { return appId; }
    public void setAppId(String appId) { this.appId = appId; }

    public String getAppSlug() { return appSlug; }
    public void setAppSlug(String appSlug) { this.appSlug = appSlug; }

    public Resource getPrivateKey() { return privateKey; }
    public void setPrivateKey(Resource privateKey) { this.privateKey = privateKey; }

    public String getWebhookSecret() { return webhookSecret; }
    public void setWebhookSecret(String webhookSecret) { this.webhookSecret = webhookSecret; }
}
