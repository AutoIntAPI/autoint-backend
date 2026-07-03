package io.autoint.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import io.micrometer.common.lang.NonNull;

@Configuration
@ConfigurationProperties(prefix = "autoint.mail")
@Getter
@Setter
public class MailProperties {

    private String provider = "resend";
    private String fromEmail;
    private String fromName = "AutoInt";
    @NonNull
    private String resendBaseUrl = "https://api.resend.com";
    private String resendApiKey;
    private boolean invitationsOnly = true;
}
