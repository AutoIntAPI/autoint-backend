package io.autoint.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.RepoProvider;
import io.autoint.enums.Severity;
import io.autoint.integration.support.IntegrationTestBase;
import io.autoint.enums.OrganizationMemberRole;
import io.autoint.model.dto.request.AddOrUpdateOrganizationMemberRequest;
import io.autoint.model.dto.request.AddPRCommentRequest;
import io.autoint.model.dto.request.AddProjectMemberRequest;
import io.autoint.model.dto.request.AnalyzePRRequest;
import io.autoint.model.dto.request.ApprovePRRequest;
import io.autoint.model.dto.request.BlockPRRequest;
import io.autoint.model.dto.request.ConnectRepoRequest;

class PRAuthorizationAnalysisIT extends IntegrationTestBase {

    @Test
    void prAnalysisAndApproval_cyclesWorkThroughControllerStack() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String reviewerToken = registerAndLogin("reviewer", "password");

        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        // Add reviewer as org member then project contributor so auth checks pass
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("reviewer@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("reviewer@test.com").role(ProjectRole.CONTRIBUTOR).build())))
            .andExpect(status().isCreated());

        ConnectRepoRequest repoRequest = ConnectRepoRequest.builder()
            .provider(RepoProvider.GITHUB)
            .repositoryUrl("https://github.com/acme/core-platform")
            .accessToken("test-token")
            .webhookSecret("pr-secret")
            .autoAnalyze(false)
            .build();

        UUID repoId = UUID.fromString(objectMapper.readTree(mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(repoRequest)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString()).get("repositoryId").asText());

        String webhookPayload = """
            {
              "action": "opened",
              "number": 17,
              "repository": {"full_name": "acme/core-platform"},
              "pull_request": {
                "title": "Add feature",
                "user": {"login": "octocat"},
                "head": {"ref": "feature"},
                "base": {"ref": "main"},
                "merged": false
              }
            }
            """;

        String signature = githubSignature(webhookPayload, "pr-secret");

        mockMvc.perform(post("/webhooks/github")
                .header("X-GitHub-Event", "pull_request")
                .header("X-Hub-Signature-256", signature)
                .contentType(APPLICATION_JSON)
                .content(webhookPayload))
            .andExpect(status().isOk());

        UUID prId = pullRequestRepository.findByRepoId(repoId).stream().findFirst().orElseThrow().getId();

        mockMvc.perform(get("/pull-requests/{prId}", prId))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests", projectId, repoId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].prNumber").value(17));

        mockMvc.perform(get("/pull-requests/{prId}/analysis/status", prId)
                .with(bearerToken(reviewerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PENDING"));

        mockMvc.perform(post("/pull-requests/{prId}/analyze", prId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(new AnalyzePRRequest())))
            .andExpect(status().isAccepted());

        pullRequestRepository.findById(prId).ifPresent(pr -> {
            pr.setAnalysisStatus(AnalysisStatus.IN_PROGRESS);
            pullRequestRepository.saveAndFlush(pr);
        });

        mockMvc.perform(post("/pull-requests/{prId}/analyze", prId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(new AnalyzePRRequest())))
            .andExpect(status().isConflict());

        pullRequestRepository.findById(prId).ifPresent(pr -> {
            pr.setAnalysisStatus(AnalysisStatus.COMPLETED);
            pr.setLlmSummary("Analysis summary");
            pr.setLlmConfidence(0.91);
            pr.setLlmSuggestedActions(new java.util.ArrayList<>(java.util.List.of("Update API")));
            pullRequestRepository.saveAndFlush(pr);
            seedBreakingChange(pr, Severity.HIGH);
        });

        mockMvc.perform(get("/pull-requests/{prId}", prId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.analysisStatus").value("COMPLETED"))
            .andExpect(jsonPath("$.breakingChanges[0].severity").value("HIGH"));

        mockMvc.perform(post("/pull-requests/{prId}/approve", prId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
            .content(toJson(approveRequest(false, "Looks good"))))
            .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(post("/pull-requests/{prId}/approve", prId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
            .content(toJson(approveRequest(true, "Looks good"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Pull request approved successfully."));

        mockMvc.perform(post("/pull-requests/{prId}/block", prId)
                .with(bearerToken(reviewerToken))
                .contentType(APPLICATION_JSON)
            .content(toJson(blockRequest("Needs changes"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Pull request blocked successfully."));

        mockMvc.perform(post("/pull-requests/{prId}/comments", prId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
            .content(toJson(commentRequest("Please update docs"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.content").value("Please update docs"));

        mockMvc.perform(get("/pull-requests/{prId}/comments", prId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].content").value("Please update docs"));

        assertThat(prCommentRepository.findByPullRequestIdOrderByCreatedAtAsc(prId)).hasSize(1);
    }

    // ── Negative path tests ───────────────────────────────────────────────────

    /** Shared setup: owner + org + project + repo + one PR ingested via webhook. */
    private SetupResult setupWithPR(String secret) throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        ConnectRepoRequest repoRequest = ConnectRepoRequest.builder()
            .provider(RepoProvider.GITHUB)
            .repositoryUrl("https://github.com/acme/core-platform")
            .accessToken("test-token")
            .webhookSecret(secret)
            .autoAnalyze(false)
            .build();

        UUID repoId = UUID.fromString(objectMapper.readTree(
            mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                    .with(bearerToken(ownerToken))
                    .contentType(APPLICATION_JSON)
                    .content(toJson(repoRequest)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString())
            .get("repositoryId").asText());

        String payload = """
            {
              "action": "opened",
              "number": 42,
              "repository": {"full_name": "acme/core-platform"},
              "pull_request": {
                "title": "Negative test PR",
                "user": {"login": "octocat"},
                "head": {"ref": "feat"},
                "base": {"ref": "main"},
                "merged": false
              }
            }
            """;

        mockMvc.perform(post("/webhooks/github")
                .header("X-GitHub-Event", "pull_request")
                .header("X-Hub-Signature-256", githubSignature(payload, secret))
                .contentType(APPLICATION_JSON)
                .content(payload))
            .andExpect(status().isOk());

        UUID prId = pullRequestRepository.findByRepoId(repoId).stream().findFirst().orElseThrow().getId();
        return new SetupResult(ownerToken, orgId, projectId, repoId, prId);
    }

    private record SetupResult(String ownerToken, UUID orgId, UUID projectId, UUID repoId, UUID prId) {}

    @Test
    void webhook_badSignature_returnsForbidden() throws Exception {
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
    void getPR_byNonMember_returnsForbidden() throws Exception {
        SetupResult s = setupWithPR("secret");
        String outsiderToken = registerAndLogin("outsider", "password");

        mockMvc.perform(get("/pull-requests/{prId}", s.prId())
                .with(bearerToken(outsiderToken)))
            .andExpect(status().isForbidden());
    }

    @Test
    void getPR_unknownId_returnsForbidden() throws Exception {
        SetupResult s = setupWithPR("secret");

        mockMvc.perform(get("/pull-requests/{prId}", UUID.randomUUID())
                .with(bearerToken(s.ownerToken())))
            .andExpect(status().isForbidden());
    }

    @Test
    void analysisStatus_byNonMember_returnsForbidden() throws Exception {
        SetupResult s = setupWithPR("secret");
        String outsiderToken = registerAndLogin("outsider", "password");

        mockMvc.perform(get("/pull-requests/{prId}/analysis/status", s.prId())
                .with(bearerToken(outsiderToken)))
            .andExpect(status().isForbidden());
    }

    @Test
    void analyze_byNonMember_returnsForbidden() throws Exception {
        SetupResult s = setupWithPR("secret");
        String outsiderToken = registerAndLogin("outsider", "password");

        mockMvc.perform(post("/pull-requests/{prId}/analyze", s.prId())
                .with(bearerToken(outsiderToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(new AnalyzePRRequest())))
            .andExpect(status().isForbidden());
    }

    @Test
    void approve_alreadyApproved_returnsConflict() throws Exception {
        SetupResult s = setupWithPR("secret");

        // Mark PR as already approved so the conflict guard fires
        pullRequestRepository.findById(s.prId()).ifPresent(pr -> {
            pr.setAnalysisStatus(AnalysisStatus.COMPLETED);
            pr.setApprovedBy(userRepository.findByEmail("owner@test.com").orElseThrow().getId());
            pullRequestRepository.saveAndFlush(pr);
        });

        var actions = mockMvc.perform(post("/pull-requests/{prId}/approve", s.prId())
                .with(bearerToken(s.ownerToken()))
                .contentType(APPLICATION_JSON)
                .content(toJson(approveRequest(true, "LGTM"))));
        assertErrorEnvelope(actions, HttpStatus.CONFLICT, "/pull-requests/" + s.prId() + "/approve");
    }

    @Test
    void approve_byNonMember_returnsForbidden() throws Exception {
        SetupResult s = setupWithPR("secret");
        String outsiderToken = registerAndLogin("outsider", "password");

        mockMvc.perform(post("/pull-requests/{prId}/approve", s.prId())
                .with(bearerToken(outsiderToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(approveRequest(true, "LGTM"))))
            .andExpect(status().isForbidden());
    }

    @Test
    void block_byNonMember_returnsForbidden() throws Exception {
        SetupResult s = setupWithPR("secret");
        String outsiderToken = registerAndLogin("outsider", "password");

        mockMvc.perform(post("/pull-requests/{prId}/block", s.prId())
                .with(bearerToken(outsiderToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(blockRequest("Needs rework"))))
            .andExpect(status().isForbidden());
    }

    @Test
    void block_missingReason_returnsBadRequest() throws Exception {
        SetupResult s = setupWithPR("secret");

        var actions = mockMvc.perform(post("/pull-requests/{prId}/block", s.prId())
                .with(bearerToken(s.ownerToken()))
                .contentType(APPLICATION_JSON)
                .content(toJson(blockRequest(""))));
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/pull-requests/" + s.prId() + "/block");
    }

    @Test
    void addComment_byNonMember_returnsForbidden() throws Exception {
        SetupResult s = setupWithPR("secret");
        String outsiderToken = registerAndLogin("outsider", "password");

        mockMvc.perform(post("/pull-requests/{prId}/comments", s.prId())
                .with(bearerToken(outsiderToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(commentRequest("Nice work"))))
            .andExpect(status().isForbidden());
    }

    @Test
    void addComment_blankContent_returnsBadRequest() throws Exception {
        SetupResult s = setupWithPR("secret");

        var actions = mockMvc.perform(post("/pull-requests/{prId}/comments", s.prId())
                .with(bearerToken(s.ownerToken()))
                .contentType(APPLICATION_JSON)
                .content(toJson(commentRequest(""))));
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/pull-requests/" + s.prId() + "/comments");
    }

    @Test
    void listComments_byNonMember_returnsForbidden() throws Exception {
        SetupResult s = setupWithPR("secret");
        String outsiderToken = registerAndLogin("outsider", "password");

        mockMvc.perform(get("/pull-requests/{prId}/comments", s.prId())
                .with(bearerToken(outsiderToken)))
            .andExpect(status().isForbidden());
    }

    @Test
    void listPRs_byNonMember_returnsForbidden() throws Exception {
        SetupResult s = setupWithPR("secret");
        String outsiderToken = registerAndLogin("outsider", "password");

        mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests",
                s.projectId(), s.repoId())
                .with(bearerToken(outsiderToken)))
            .andExpect(status().isForbidden());
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String githubSignature(String payload, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        return "sha256=" + HexFormat.of().formatHex(raw);
    }

    private ApprovePRRequest approveRequest(boolean acknowledgeBreaking, String comment) {
        ApprovePRRequest req = new ApprovePRRequest();
        req.setAcknowledgeBreakingChanges(acknowledgeBreaking);
        req.setComment(comment);
        return req;
    }

    private BlockPRRequest blockRequest(String reason) {
        BlockPRRequest req = new BlockPRRequest();
        req.setReason(reason);
        return req;
    }

    private AddPRCommentRequest commentRequest(String content) {
        AddPRCommentRequest req = new AddPRCommentRequest();
        req.setContent(content);
        return req;
    }
}
