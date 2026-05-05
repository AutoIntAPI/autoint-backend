package io.autoint.controller;

import static org.mockito.BDDMockito.willDoNothing;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

import io.autoint.controller.support.ControllerTestBase;

class WebhookControllerTest extends ControllerTestBase {

    @Test
    void handleGitHubWebhook_validRequest_returns200() throws Exception {
        willDoNothing().given(webhookService).handleGitHubWebhook("pull_request", "sig", "{}" );

        mockMvc.perform(post("/webhooks/github")
                .contentType(APPLICATION_JSON)
                .header("X-GitHub-Event", "pull_request")
                .header("X-Hub-Signature-256", "sig")
                .content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("GitHub webhook received."));
    }

    @Test
    void handleGitLabWebhook_validRequest_returns200() throws Exception {
        willDoNothing().given(webhookService).handleGitLabWebhook("Merge Request Hook", "token", "{}" );

        mockMvc.perform(post("/webhooks/gitlab")
                .contentType(APPLICATION_JSON)
                .header("X-Gitlab-Event", "Merge Request Hook")
                .header("X-Gitlab-Token", "token")
                .content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("GitLab webhook received."));
    }
}
