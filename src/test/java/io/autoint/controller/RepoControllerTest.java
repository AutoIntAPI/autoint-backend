package io.autoint.controller;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.enums.RepoProvider;
import io.autoint.model.dto.request.ConnectRepoRequest;
import io.autoint.model.dto.request.UpdateRepoRequest;
import io.autoint.model.dto.response.ConnectRepoResponse;
import io.autoint.model.dto.response.RepoDetailResponse;
import io.autoint.model.dto.response.RepoSummaryResponse;

class RepoControllerTest extends ControllerTestBase {

    @Test
    void connectRepo_validRequest_returns201() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        ConnectRepoRequest request = ConnectRepoRequest.builder()
            .provider(RepoProvider.GITHUB)
            .repositoryUrl("https://github.com/acme/repo")
            .accessToken("token")
            .autoAnalyze(true)
            .build();

        ConnectRepoResponse response = ConnectRepoResponse.builder()
            .repositoryId(UUID.randomUUID())
            .name("repo")
            .provider("GITHUB")
            .webhookUrl("https://hooks.example.com")
            .webhookSecret("secret")
            .status("CONNECTED")
            .createdAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(repoService.connectRepo(eq(projectId), eq(userId), any(ConnectRepoRequest.class)))
            .willReturn(response);

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.repositoryId").value(response.getRepositoryId().toString()))
            .andExpect(jsonPath("$.provider").value("GITHUB"));
    }

    @Test
    void connectRepo_invalidRequest_returns400() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        ConnectRepoRequest request = ConnectRepoRequest.builder()
            .provider(null)
            .repositoryUrl("not-a-url")
            .accessToken("")
            .build();

        var actions = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/repos")
            .andExpect(jsonPath("$.message", containsString("provider")));
    }

    @Test
    void listRepos_unauthenticated_returns403() throws Exception {
        UUID projectId = UUID.randomUUID();
        mockMvc.perform(get("/projects/{projectId}/repos", projectId))
            .andExpect(status().isForbidden());
    }

    @Test
    void listRepos_validRequest_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        RepoSummaryResponse summary = RepoSummaryResponse.builder()
            .id(UUID.randomUUID())
            .name("repo")
            .provider("GITHUB")
            .fullName("acme/repo")
            .status("CONNECTED")
            .createdAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(repoService.listRepos(eq(projectId), eq(userId))).willReturn(List.of(summary));

        mockMvc.perform(get("/projects/{projectId}/repos", projectId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(summary.getId().toString()))
            .andExpect(jsonPath("$[0].fullName").value("acme/repo"));
    }

    @Test
    void getRepo_validRequest_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID repoId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        RepoDetailResponse detail = RepoDetailResponse.builder()
            .id(repoId)
            .name("repo")
            .provider("GITHUB")
            .fullName("acme/repo")
            .repositoryUrl("https://github.com/acme/repo")
            .defaultBranch("main")
            .webhookStatus("ACTIVE")
            .autoAnalyze(true)
            .dependencyCount(0)
            .apiEndpointCount(0)
            .projectCount(1)
            .createdAt(Instant.parse("2024-01-01T00:00:00Z"))
            .updatedAt(Instant.parse("2024-01-02T00:00:00Z"))
            .build();

        given(repoService.getRepo(eq(repoId), eq(projectId), eq(userId))).willReturn(detail);

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(repoId.toString()))
            .andExpect(jsonPath("$.name").value("repo"));
    }

    @Test
    void updateRepo_invalidApprovals_returns400() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID repoId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        UpdateRepoRequest request = UpdateRepoRequest.builder().requiredApprovals(-1).build();

        var actions = mockMvc.perform(patch("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST,
            "/projects/" + projectId + "/repos/" + repoId)
            .andExpect(jsonPath("$.message", containsString("requiredApprovals")));
    }

    @Test
    void deleteRepo_withParam_passesFlagToService() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID repoId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        mockMvc.perform(delete("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .param("deleteAnalysisHistory", "true")
                .with(bearerToken(token)))
            .andExpect(status().isNoContent());

        ArgumentCaptor<Boolean> captor = ArgumentCaptor.forClass(Boolean.class);
        org.mockito.Mockito.verify(repoService)
            .deleteRepo(eq(repoId), eq(projectId), eq(userId), captor.capture());
        assertThat(captor.getValue()).isTrue();
    }

    @Test
    void checkRepoCredentials_validRequest_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        ConnectRepoRequest request = ConnectRepoRequest.builder()
            .provider(RepoProvider.GITHUB)
            .repositoryUrl("https://github.com/acme/repo")
            .accessToken("token")
            .build();

        given(repoService.isValidRepoCredentials(any(ConnectRepoRequest.class))).willReturn(true);

        mockMvc.perform(get("/repos/test-credentials")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").value(true));
    }
}
