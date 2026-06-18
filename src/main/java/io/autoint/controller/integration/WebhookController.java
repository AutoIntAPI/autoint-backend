package io.autoint.controller.integration;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.shared.MessageResponse;
import io.autoint.service.integration.WebhookService;

@RestController
@RequestMapping("/api/webhooks")
public class WebhookController {

    private final WebhookService webhookService;

    public WebhookController(WebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @PostMapping("/github")
    public ResponseEntity<MessageResponse> handleGitHubWebhook(
            @RequestHeader(value = "X-GitHub-Event", required = false) String eventType,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signatureHeader,
            @RequestBody String rawBody) {
        webhookService.handleGitHubWebhook(eventType, signatureHeader, rawBody);
        return ResponseEntity.ok(MessageResponse.builder().message("GitHub webhook received.").build());
    }

    @PostMapping("/gitlab")
    public ResponseEntity<MessageResponse> handleGitLabWebhook(
            @RequestHeader(value = "X-Gitlab-Event", required = false) String eventType,
            @RequestHeader(value = "X-Gitlab-Token", required = false) String tokenHeader,
            @RequestBody String rawBody) {
        webhookService.handleGitLabWebhook(eventType, tokenHeader, rawBody);
        return ResponseEntity.ok(MessageResponse.builder().message("GitLab webhook received.").build());
    }
}
