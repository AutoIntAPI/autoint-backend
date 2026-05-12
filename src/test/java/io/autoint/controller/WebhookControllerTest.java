package io.autoint.controller;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.enums.RepoProvider;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.Repo;

class WebhookControllerTest extends ControllerTestBase {

    // ─── GitHub Webhook ────────────────────────────────────────────────────────

    @Test
    void handleGitHubWebhook_missingEventHeader_returnsClientError() throws Exception {
        // No X-GitHub-Event header — service throws IllegalArgumentException → 4xx
        mockMvc.perform(post("/webhooks/github")
                .contentType(APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().is4xxClientError());
    }

    @Test
    void handleGitHubWebhook_unknownRepo_returns404() throws Exception {
        // Repo not seeded — service throws NotFoundException
        String payload = """
            {"repository":{"full_name":"unknown/repo"}}
            """;

        mockMvc.perform(post("/webhooks/github")
                .contentType(APPLICATION_JSON)
                .header("X-GitHub-Event", "pull_request")
                .header("X-Hub-Signature-256", "sha256=fakesig")
                .content(payload))
            .andExpect(status().isNotFound());
    }

    @Test
    void handleGitHubWebhook_seededRepo_invalidSignature_returns401() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Project project = projectRepository.findById(projectId).orElseThrow();
        Repo repo = createRepo(project, ownerId, "acme/webhook-repo", RepoProvider.GITHUB);

        String payload = """
            {"repository":{"full_name":"acme/webhook-repo"},"action":"opened","number":1,
             "pull_request":{"title":"Test PR","user":{"login":"dev"},
             "head":{"ref":"feature"},"base":{"ref":"main"}}}
            """;

        // Wrong signature for this repo's secret
        mockMvc.perform(post("/webhooks/github")
                .contentType(APPLICATION_JSON)
                .header("X-GitHub-Event", "pull_request")
                .header("X-Hub-Signature-256", "sha256=invalidsignature")
                .content(payload))
            .andExpect(status().isUnauthorized());
    }

    // ─── GitLab Webhook ────────────────────────────────────────────────────────

    @Test
    void handleGitLabWebhook_missingEventHeader_returnsClientError() throws Exception {
        // No X-Gitlab-Event — service throws IllegalArgumentException → 4xx
        mockMvc.perform(post("/webhooks/gitlab")
                .contentType(APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().is4xxClientError());
    }

    @Test
    void handleGitLabWebhook_unknownRepo_returns404() throws Exception {
        String payload = """
            {"project":{"path_with_namespace":"unknown/repo"}}
            """;

        mockMvc.perform(post("/webhooks/gitlab")
                .contentType(APPLICATION_JSON)
                .header("X-Gitlab-Event", "Merge Request Hook")
                .header("X-Gitlab-Token", "sometoken")
                .content(payload))
            .andExpect(status().isNotFound());
    }
}
