package io.autoint.service.integration.email;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import io.autoint.config.MailProperties;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class ResendEmailClient {

    private final MailProperties mailProperties;
    private final RestClient restClient;

    public ResendEmailClient(MailProperties mailProperties) {
        this.mailProperties = mailProperties;
        this.restClient = RestClient.builder()
                .baseUrl(mailProperties.getResendBaseUrl())
                .build();
    }

    public void send(OutboundEmail email) {
        try {
            ResendSendEmailResponse response = restClient.post()
                    .uri("/emails")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + mailProperties.getResendApiKey())
                    .body(new ResendSendEmailRequest(
                            email.from(),
                            List.of(email.to()),
                            email.subject(),
                            null,
                            email.html()))
                    .retrieve()
                    .body(ResendSendEmailResponse.class);

            if (response != null && response.id() != null && !response.id().isBlank()) {
                log.debug("Resend accepted email for {} with id {}", email.to(), response.id());
            }
        } catch (Exception ex) {
            log.warn("Resend email send failed for {}: {}", email.to(), ex.getMessage());
        }
    }

    private record ResendSendEmailRequest(
            String from,
            List<String> to,
            String subject,
            String text,
            String html) {
    }

    private record ResendSendEmailResponse(String id) {
    }
}
