package io.autoint.service.integration.client;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import io.autoint.config.OutboundHttpClientFactory;
import io.autoint.config.SlackWebhookProperties;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.SlackNotificationException;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class SlackService {

    private final WebClient webClient;
    private final SlackWebhookProperties slackWebhookProperties;

    public SlackService(
            OutboundHttpClientFactory httpClientFactory,
            SlackWebhookProperties slackWebhookProperties) {
        this.webClient = httpClientFactory.webClientBuilder().build();
        this.slackWebhookProperties = slackWebhookProperties;
    }

    /**
     * Sends a plain-text message to the given Slack incoming webhook URL.
     */
    public void sendMessage(String webhookUrl, String text) {
        String normalizedWebhookUrl = normalizeAndValidateWebhookUrl(webhookUrl);
        try {
            webClient.post()
                    .uri(normalizedWebhookUrl)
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

    public String normalizeAndValidateWebhookUrl(String webhookUrl) {
        if (webhookUrl == null || webhookUrl.isBlank()) {
            throw new BadRequestException("Slack webhook URL is required.");
        }

        URI uri;
        try {
            uri = URI.create(webhookUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Slack webhook URL must be valid.");
        }

        if (uri.getScheme() == null || !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new BadRequestException("Slack webhook URL must use HTTPS.");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BadRequestException("Slack webhook URL host is required.");
        }

        String normalizedHost = host.toLowerCase(Locale.ROOT);
        boolean allowed = slackWebhookProperties.getAllowedHosts().stream()
                .map(value -> value.toLowerCase(Locale.ROOT))
                .anyMatch(allowedHost -> normalizedHost.equals(allowedHost) || normalizedHost.endsWith("." + allowedHost));
        if (!allowed) {
            throw new BadRequestException("Slack webhook URL host is not allowed.");
        }

        rejectPrivateNetworkTargets(normalizedHost);
        return uri.toString();
    }

    private void rejectPrivateNetworkTargets(String host) {
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress address : addresses) {
                if (address.isAnyLocalAddress()
                        || address.isLoopbackAddress()
                        || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress()
                        || address.isMulticastAddress()) {
                    throw new BadRequestException("Slack webhook URL must resolve to a public address.");
                }
            }
        } catch (UnknownHostException ex) {
            throw new BadRequestException("Slack webhook URL host could not be resolved.");
        }
    }

    private record SlackMessagePayload(String text) {
    }
}
