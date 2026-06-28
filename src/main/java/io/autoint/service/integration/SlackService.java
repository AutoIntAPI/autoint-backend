package io.autoint.service.integration;

import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import io.autoint.config.OutboundHttpClientFactory;
import io.autoint.exception.SlackNotificationException;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class SlackService {

    private final WebClient webClient;

    public SlackService(OutboundHttpClientFactory httpClientFactory) {
        this.webClient = httpClientFactory.webClientBuilder().build();
    }

    /**
     * Sends a plain-text message to the given Slack incoming webhook URL.
     */
    public void sendMessage(String webhookUrl, String text) {
        try {
            webClient.post()
                    .uri(webhookUrl)
                    .header("Content-Type", "application/json")
                    .bodyValue(new SlackMessagePayload(text == null ? "" : text))
                    .retrieve()
                    .toBodilessEntity()
                    .block();
        } catch (WebClientResponseException ex) {
            log.warn("Slack webhook returned HTTP status {}", ex.getStatusCode().value());
            throw new SlackNotificationException("Slack returned an error.");
        } catch (Exception ex) {
            log.warn("Slack webhook delivery failed. exceptionType={}", ex.getClass().getSimpleName());
            throw new SlackNotificationException("Failed to deliver Slack message.", ex);
        }
    }

    private record SlackMessagePayload(String text) {
    }
}
