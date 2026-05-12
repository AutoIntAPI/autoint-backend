package io.autoint.controller;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.enums.RepoProvider;
import io.autoint.enums.WebhookStatus;
import io.autoint.model.dto.request.ConnectRepoRequest;
import io.autoint.model.dto.request.UpdateRepoRequest;
import io.autoint.model.entity.Project;

class RepoControllerTest extends ControllerTestBase {

    // Helper: build a valid ConnectRepoRequest
    private ConnectRepoRequest validConnectRequest() {
        return ConnectRepoRequest.builder()
            .provider(RepoProvider.GITHUB)
            .repositoryUrl("https://github.com/acme/repo")
            .accessToken("ghp_testtoken")
            .build();
    }

    // Helper: seed a repo directly (bypasses GitHub API call)
    private UUID seedRepo(UUID projectId, UUID connectedBy) {
        Project project = projectRepository.findById(projectId).orElseThrow();
        io.autoint.model.entity.Repo repo = createRepo(project, connectedBy,
            "acme/repo", RepoProvider.GITHUB);
        return repo.getId();
    }

    // ─── Connect Repo ────────────────────────────────────────────────────────────

    @Test
    void connectRepo_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/projects/{projectId}/repos", UUID.randomUUID())
                .contentType(APPLICATION_JSON)
                .content(toJson(validConnectRequest())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void connectRepo_missingProvider_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");

        ConnectRepoRequest bad = ConnectRepoRequest.builder()
            .provider(null)
            .repositoryUrl("https://github.com/acme/repo")
            .accessToken("ghp_token")
            .build();

        var actions = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(bad)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/repos")
            .andExpect(jsonPath("$.message", containsString("provider")));
    }

    @Test
    void connectRepo_invalidUrl_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");

        ConnectRepoRequest bad = ConnectRepoRequest.builder()
            .provider(RepoProvider.GITHUB)
            .repositoryUrl("not-a-url")
            .accessToken("ghp_token")
            .build();

        var actions = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(bad)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/repos");
    }

    @Test
    void connectRepo_blankAccessToken_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");

        ConnectRepoRequest bad = ConnectRepoRequest.builder()
            .provider(RepoProvider.GITHUB)
            .repositoryUrl("https://github.com/acme/repo")
            .accessToken("   ")
            .build();

        var actions = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(bad)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/repos");
    }

    // ─── List Repos ──────────────────────────────────────────────────────────────

    @Test
    void listRepos_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/projects/{projectId}/repos", UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void listRepos_ownerCanList_returns200() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        seedRepo(projectId, ownerId);

        mockMvc.perform(get("/projects/{projectId}/repos", projectId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].fullName").value("acme/repo"))
            .andExpect(jsonPath("$[0].provider").value("GITHUB"));
    }

    @Test
    void listRepos_nonMember_returns403() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org");
        UUID projectId = createProject(ownerToken, orgId, "Project");

        String outsiderToken = registerAndLogin("outsider", "password");

        var actions = mockMvc.perform(get("/projects/{projectId}/repos", projectId)
                .with(bearerToken(outsiderToken)));

        assertErrorEnvelope(actions, HttpStatus.FORBIDDEN, "/projects/" + projectId + "/repos");
    }

    // ─── Get Repo ─────────────────────────────────────────────────────────────────

    @Test
    void getRepo_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}",
                UUID.randomUUID(), UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void getRepo_ownerCanGet_returns200() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        UUID repoId = seedRepo(projectId, ownerId);

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(repoId.toString()))
            .andExpect(jsonPath("$.fullName").value("acme/repo"));
    }

    @Test
    void getRepo_nonMember_returns403() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org");
        UUID projectId = createProject(ownerToken, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        UUID repoId = seedRepo(projectId, ownerId);

        String outsiderToken = registerAndLogin("outsider", "password");

        var actions = mockMvc.perform(get("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(outsiderToken)));

        assertErrorEnvelope(actions, HttpStatus.FORBIDDEN,
            "/projects/" + projectId + "/repos/" + repoId);
    }

    // ─── Update Repo ──────────────────────────────────────────────────────────────

    @Test
    void updateRepo_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(patch("/projects/{projectId}/repos/{repoId}",
                UUID.randomUUID(), UUID.randomUUID())
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateRepoRequest.builder().defaultBranch("main").build())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void updateRepo_negativeRequiredApprovals_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        UUID repoId = seedRepo(projectId, ownerId);

        var actions = mockMvc.perform(patch("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateRepoRequest.builder().requiredApprovals(-1).build())));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST,
            "/projects/" + projectId + "/repos/" + repoId)
            .andExpect(jsonPath("$.message", containsString("requiredApprovals")));
    }

    @Test
    void updateRepo_validRequest_returns200() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        UUID repoId = seedRepo(projectId, ownerId);

        mockMvc.perform(patch("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateRepoRequest.builder()
                    .defaultBranch("develop")
                    .autoAnalyze(false)
                    .build())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(repoId.toString()));
    }

    // ─── Delete Repo ──────────────────────────────────────────────────────────────

    @Test
    void deleteRepo_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(delete("/projects/{projectId}/repos/{repoId}",
                UUID.randomUUID(), UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void deleteRepo_ownerCanDelete_returns204() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        UUID repoId = seedRepo(projectId, ownerId);

        mockMvc.perform(delete("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(token)))
            .andExpect(status().isNoContent());
    }

    @Test
    void deleteRepo_withDeleteHistoryFlag_returns204() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        UUID repoId = seedRepo(projectId, ownerId);

        mockMvc.perform(delete("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .param("deleteAnalysisHistory", "true")
                .with(bearerToken(token)))
            .andExpect(status().isNoContent());
    }

    // ─── Test Credentials ─────────────────────────────────────────────────────────

    @Test
    void checkRepoCredentials_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/repos/test-credentials")
                .contentType(APPLICATION_JSON)
                .content(toJson(validConnectRequest())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void checkRepoCredentials_authenticated_returns200WithBoolean() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(get("/repos/test-credentials")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(validConnectRequest())))
            .andExpect(status().isOk())
            // Service returns true/false — either is a valid boolean response
            .andExpect(jsonPath("$").isBoolean());
    }
}
