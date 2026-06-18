package io.autoint.service.integration;

import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import io.autoint.exception.SlackNotificationException;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class SlackService {

    private final WebClient webClient;

    public SlackService(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.build();
    }

    /**
     * Sends a plain-text message to the given Slack incoming webhook URL.
     */
    public void sendMessage(String webhookUrl, String text) {
        String payload = "{\"text\": \"" + escapeJson(text) + "\"}";
        try {
            webClient.post()
                    .uri(webhookUrl)
                    .header("Content-Type", "application/json")
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .block();
        } catch (WebClientResponseException ex) {
            log.warn("Slack webhook returned error status {}: {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new SlackNotificationException(
                    "Slack returned an error: " + ex.getStatusCode() + " — " + ex.getResponseBodyAsString());
        } catch (Exception ex) {
            log.warn("Failed to deliver Slack message to {}: {}", webhookUrl, ex.getMessage());
            throw new SlackNotificationException("Failed to deliver Slack message: " + ex.getMessage(), ex);
        }
    }

    private String escapeJson(String text) {
        if (text == null)
            return "";
        return text.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
