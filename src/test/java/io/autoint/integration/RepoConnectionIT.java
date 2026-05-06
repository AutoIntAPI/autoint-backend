package io.autoint.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.autoint.enums.RepoProvider;
import io.autoint.enums.RepoStatus;
import io.autoint.exception.UnauthorizedException;
import io.autoint.integration.support.IntegrationTestBase;
import io.autoint.model.dto.request.ConnectRepoRequest;
import io.autoint.model.dto.request.UpdateRepoRequest;

class RepoConnectionIT extends IntegrationTestBase {

    @Test
    void connectUpdateReconnectAndDeleteRepo_flowWorks() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        ConnectRepoRequest connectRequest = ConnectRepoRequest.builder()
            .provider(RepoProvider.GITHUB)
            .repositoryUrl("https://github.com/acme/app")
            .accessToken("test-token")
            .webhookSecret("webhook-secret")
            .autoAnalyze(false)
            .defaultBranch("main")
            .build();

        var connectResult = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(connectRequest)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.provider").value("GITHUB"))
            .andReturn();

        UUID repoId = UUID.fromString(objectMapper.readTree(connectResult.getResponse().getContentAsString())
            .get("repositoryId").asText());

        assertThat(repoRepository.findById(repoId)).isPresent();
        assertThat(repoRepository.findById(repoId).orElseThrow().getStatus()).isEqualTo(RepoStatus.CONNECTED);

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(connectRequest)))
            .andExpect(status().isConflict());

        mockMvc.perform(get("/repos/test-credentials")
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(connectRequest)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").value(true));

        given(gitHubApiClient.fetchRepo("acme/app", "bad-token"))
            .willThrow(new UnauthorizedException("bad token"));

        mockMvc.perform(get("/repos/test-credentials")
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(ConnectRepoRequest.builder()
                    .provider(RepoProvider.GITHUB)
                    .repositoryUrl("https://github.com/acme/app")
                    .accessToken("bad-token")
                    .build())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").value(false));

        mockMvc.perform(patch("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateRepoRequest.builder()
                    .defaultBranch("develop")
                    .requiredApprovals(2)
                    .refreshWebhook(true)
                    .build())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.defaultBranch").value("develop"))
            .andExpect(jsonPath("$.settings.requiredApprovals").value(2));

        repoRepository.findById(repoId).ifPresent(repo -> {
            repo.setStatus(RepoStatus.DISCONNECTED);
            repoRepository.saveAndFlush(repo);
        });

        mockMvc.perform(patch("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateRepoRequest.builder().reconnect(true).build())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.defaultBranch").value("develop"));

        assertThat(repoRepository.findById(repoId).orElseThrow().getStatus()).isEqualTo(RepoStatus.CONNECTED);

        mockMvc.perform(delete("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isNoContent());

        assertThat(repoRepository.findById(repoId)).isEmpty();
    }
}