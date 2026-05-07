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

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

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

    // ── Negative path tests ───────────────────────────────────────────────────

    @Test
    void connectRepo_unauthenticated_returnsUnauthorized() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .contentType(APPLICATION_JSON)
                .content(toJson(ConnectRepoRequest.builder()
                    .provider(RepoProvider.GITHUB)
                    .repositoryUrl("https://github.com/acme/app")
                    .accessToken("token")
                    .webhookSecret("secret")
                    .build())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void connectRepo_byNonMember_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String outsiderToken = registerAndLogin("outsider", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(outsiderToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(ConnectRepoRequest.builder()
                    .provider(RepoProvider.GITHUB)
                    .repositoryUrl("https://github.com/acme/app")
                    .accessToken("token")
                    .webhookSecret("secret")
                    .build())))
            .andExpect(status().isForbidden());
    }

    @Test
    void connectRepo_invalidUrl_returnsBadRequest() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        var actions = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(ConnectRepoRequest.builder()
                    .provider(RepoProvider.GITHUB)
                    .repositoryUrl("not-a-url")
                    .accessToken("token")
                    .webhookSecret("secret")
                    .build())));
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/repos");
    }

    @Test
    void connectRepo_unknownProject_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");

        mockMvc.perform(post("/projects/{projectId}/repos", UUID.randomUUID())
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(ConnectRepoRequest.builder()
                    .provider(RepoProvider.GITHUB)
                    .repositoryUrl("https://github.com/acme/app")
                    .accessToken("token")
                    .webhookSecret("secret")
                    .build())))
            .andExpect(status().isForbidden());
    }

    @Test
    void updateRepo_unknownRepo_returnsNotFound() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        mockMvc.perform(patch("/projects/{projectId}/repos/{repoId}", projectId, UUID.randomUUID())
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateRepoRequest.builder().defaultBranch("main").build())))
            .andExpect(status().isNotFound());
    }

    @Test
    void updateRepo_byNonMember_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String outsiderToken = registerAndLogin("outsider", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        var connectResult = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(ConnectRepoRequest.builder()
                    .provider(RepoProvider.GITHUB)
                    .repositoryUrl("https://github.com/acme/app")
                    .accessToken("token")
                    .webhookSecret("secret")
                    .autoAnalyze(false)
                    .build())))
            .andExpect(status().isCreated())
            .andReturn();
        UUID repoId = UUID.fromString(objectMapper.readTree(
            connectResult.getResponse().getContentAsString()).get("repositoryId").asText());

        mockMvc.perform(patch("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(outsiderToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateRepoRequest.builder().defaultBranch("develop").build())))
            .andExpect(status().isForbidden());
    }

    @Test
    void deleteRepo_byNonMember_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String outsiderToken = registerAndLogin("outsider", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        var connectResult = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(ConnectRepoRequest.builder()
                    .provider(RepoProvider.GITHUB)
                    .repositoryUrl("https://github.com/acme/app")
                    .accessToken("token")
                    .webhookSecret("secret")
                    .autoAnalyze(false)
                    .build())))
            .andExpect(status().isCreated())
            .andReturn();
        UUID repoId = UUID.fromString(objectMapper.readTree(
            connectResult.getResponse().getContentAsString()).get("repositoryId").asText());

        mockMvc.perform(delete("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                .with(bearerToken(outsiderToken)))
            .andExpect(status().isForbidden());
    }

    @Test
    void deleteRepo_unknownRepo_returnsNotFound() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        mockMvc.perform(delete("/projects/{projectId}/repos/{repoId}", projectId, UUID.randomUUID())
                .with(bearerToken(ownerToken)))
            .andExpect(status().isNotFound());
    }

    @Test
    void webhook_invalidSignature_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(ConnectRepoRequest.builder()
                    .provider(RepoProvider.GITHUB)
                    .repositoryUrl("https://github.com/acme/core-platform")
                    .accessToken("token")
                    .webhookSecret("real-secret")
                    .autoAnalyze(false)
                    .build())))
            .andExpect(status().isCreated());

        String payload = "{\"action\":\"opened\",\"number\":1," +
            "\"repository\":{\"full_name\":\"acme/core-platform\"}," +
            "\"pull_request\":{\"title\":\"T\",\"user\":{\"login\":\"u\"}," +
            "\"head\":{\"ref\":\"feat\"},\"base\":{\"ref\":\"main\"},\"merged\":false}}";

        mockMvc.perform(post("/webhooks/github")
                .header("X-GitHub-Event", "pull_request")
                .header("X-Hub-Signature-256", "sha256=badsignature")
                .contentType(APPLICATION_JSON)
                .content(payload))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void webhook_unknownRepo_returnsNotFound() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        // Connect a real repo so its secret is stored; payload references a different repo
        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(ConnectRepoRequest.builder()
                    .provider(RepoProvider.GITHUB)
                    .repositoryUrl("https://github.com/acme/core-platform")
                    .accessToken("token")
                    .webhookSecret("secret")
                    .autoAnalyze(false)
                    .build())))
            .andExpect(status().isCreated());

        String payload = "{\"action\":\"opened\",\"number\":1," +
            "\"repository\":{\"full_name\":\"acme/does-not-exist\"}," +
            "\"pull_request\":{\"title\":\"T\",\"user\":{\"login\":\"u\"}," +
            "\"head\":{\"ref\":\"feat\"},\"base\":{\"ref\":\"main\"},\"merged\":false}}";
        String sig = hmacSha256(payload, "secret");

        mockMvc.perform(post("/webhooks/github")
                .header("X-GitHub-Event", "pull_request")
                .header("X-Hub-Signature-256", sig)
                .contentType(APPLICATION_JSON)
                .content(payload))
            .andExpect(status().isNotFound());
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String hmacSha256(String payload, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        return "sha256=" + HexFormat.of().formatHex(raw);
    }
}
