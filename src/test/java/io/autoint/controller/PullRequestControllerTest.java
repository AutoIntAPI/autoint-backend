package io.autoint.controller;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import io.autoint.enums.RepoProvider;
import io.autoint.model.dto.request.AddPRCommentRequest;
import io.autoint.model.dto.request.ApprovePRRequest;
import io.autoint.model.dto.request.BlockPRRequest;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.PullRequest;
import io.autoint.model.entity.Repo;

class PullRequestControllerTest extends ControllerTestBase {

    // Helper: seed a repo and return it
    private Repo seedRepo(UUID projectId, UUID connectedBy) {
        Project project = projectRepository.findById(projectId).orElseThrow();
        return createRepo(project, connectedBy, "acme/repo", RepoProvider.GITHUB);
    }

    // Helper: seed a PR and return it
    private PullRequest seedPR(UUID repoId, int prNumber, PRStatus status) {
        return seedPullRequest(repoId, prNumber, "Fix #" + prNumber, status,
            AnalysisStatus.PENDING, "author");
    }

    // ─── List Pull Requests ───────────────────────────────────────────────────────

    @Test
    void listPullRequests_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests",
                UUID.randomUUID(), UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void listPullRequests_authenticated_unknownProject_returns403() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests",
                UUID.randomUUID(), UUID.randomUUID())
                .with(bearerToken(token)))
            .andExpect(status().isForbidden());
    }

    @Test
    void listPullRequests_authenticated_unknownRepo_returnsEmptyList() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");

        mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests",
                projectId, UUID.randomUUID())
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray());
    }

    @Test
    void listPullRequests_withStatusFilter_returnsMatchingPRs() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        seedPR(repo.getId(), 1, PRStatus.OPEN);
        seedPR(repo.getId(), 2, PRStatus.MERGED);

        mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests",
                projectId, repo.getId())
                .param("status", "OPEN")
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].status").value("OPEN"));
    }

    @Test
    void listPullRequests_withAuthorFilter_returnsMatchingPRs() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        seedPullRequest(repo.getId(), 1, "Fix", PRStatus.OPEN, AnalysisStatus.PENDING, "alice");
        seedPullRequest(repo.getId(), 2, "Fix", PRStatus.OPEN, AnalysisStatus.PENDING, "bob");

        mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests",
                projectId, repo.getId())
                .param("author", "alice")
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].author").value("alice"));
    }

    @Test
    void listPullRequests_invalidStatusValue_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID projectId = UUID.randomUUID();
        UUID repoId = UUID.randomUUID();

        var actions = mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests",
                projectId, repoId)
                .param("status", "INVALID_STATUS")
                .with(bearerToken(token)));

        actions.andExpect(status().isBadRequest());
    }

    // ─── Get Pull Request ──────────────────────────────────────────────────────────

    @Test
    void getPullRequest_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/pull-requests/{prId}", UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void getPullRequest_seededPR_returns200() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        PullRequest pr = seedPR(repo.getId(), 42, PRStatus.OPEN);

        mockMvc.perform(get("/pull-requests/{prId}", pr.getId())
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(pr.getId().toString()))
            .andExpect(jsonPath("$.prNumber").value(42));
    }

    @Test
    void getPullRequest_notFound_returns403or404() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID nonExistent = UUID.randomUUID();

        // AuthorizationService.requirePRAccess throws ForbiddenException when PR not found
        mockMvc.perform(get("/pull-requests/{prId}", nonExistent)
                .with(bearerToken(token)))
            .andExpect(status().is4xxClientError());
    }

    // ─── Analyze Pull Request ─────────────────────────────────────────────────────

    @Test
    void analyzePullRequest_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/pull-requests/{prId}/analyze", UUID.randomUUID())
                .contentType(APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void analyzePullRequest_seededPR_returns202() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        PullRequest pr = seedPR(repo.getId(), 1, PRStatus.OPEN);

        mockMvc.perform(post("/pull-requests/{prId}/analyze", pr.getId())
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.message").exists());
    }

    // ─── Get Analysis Status ──────────────────────────────────────────────────────

    @Test
    void getAnalysisStatus_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/pull-requests/{prId}/analysis/status", UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void getAnalysisStatus_seededPR_returns200() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        PullRequest pr = seedPR(repo.getId(), 1, PRStatus.OPEN);

        mockMvc.perform(get("/pull-requests/{prId}/analysis/status", pr.getId())
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").exists());
    }

    // ─── Approve Pull Request ─────────────────────────────────────────────────────

    @Test
    void approvePullRequest_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/pull-requests/{prId}/approve", UUID.randomUUID())
                .contentType(APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void approvePullRequest_missingAcknowledge_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        PullRequest pr = seedPR(repo.getId(), 1, PRStatus.OPEN);

        ApprovePRRequest request = new ApprovePRRequest();
        // acknowledgeBreakingChanges is null

        var actions = mockMvc.perform(post("/pull-requests/{prId}/approve", pr.getId())
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/pull-requests/" + pr.getId() + "/approve")
            .andExpect(jsonPath("$.message", containsString("acknowledgeBreakingChanges")));
    }

    @Test
    void approvePullRequest_validRequest_returns200() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        PullRequest pr = seedPR(repo.getId(), 1, PRStatus.OPEN);

        ApprovePRRequest request = new ApprovePRRequest();
        request.setAcknowledgeBreakingChanges(true);

        mockMvc.perform(post("/pull-requests/{prId}/approve", pr.getId())
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").exists());
    }

    // ─── Block Pull Request ───────────────────────────────────────────────────────

    @Test
    void blockPullRequest_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/pull-requests/{prId}/block", UUID.randomUUID())
                .contentType(APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void blockPullRequest_blankReason_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        PullRequest pr = seedPR(repo.getId(), 1, PRStatus.OPEN);

        BlockPRRequest request = new BlockPRRequest();
        request.setReason("   ");

        var actions = mockMvc.perform(post("/pull-requests/{prId}/block", pr.getId())
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/pull-requests/" + pr.getId() + "/block")
            .andExpect(jsonPath("$.message", containsString("reason")));
    }

    @Test
    void blockPullRequest_validRequest_returns200() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        PullRequest pr = seedPR(repo.getId(), 1, PRStatus.OPEN);

        BlockPRRequest request = new BlockPRRequest();
        request.setReason("Security vulnerability detected");

        mockMvc.perform(post("/pull-requests/{prId}/block", pr.getId())
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Pull request blocked successfully."));
    }

    // ─── PR Comments ──────────────────────────────────────────────────────────────

    @Test
    void addPRComment_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/pull-requests/{prId}/comments", UUID.randomUUID())
                .contentType(APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void addPRComment_blankContent_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        PullRequest pr = seedPR(repo.getId(), 1, PRStatus.OPEN);

        AddPRCommentRequest request = new AddPRCommentRequest();
        request.setContent("   ");

        var actions = mockMvc.perform(post("/pull-requests/{prId}/comments", pr.getId())
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/pull-requests/" + pr.getId() + "/comments")
            .andExpect(jsonPath("$.message", containsString("content")));
    }

    @Test
    void addPRComment_validRequest_returns201() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        PullRequest pr = seedPR(repo.getId(), 1, PRStatus.OPEN);

        AddPRCommentRequest request = new AddPRCommentRequest();
        request.setContent("LGTM");

        mockMvc.perform(post("/pull-requests/{prId}/comments", pr.getId())
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.content").value("LGTM"))
            .andExpect(jsonPath("$.commentId").exists());
    }

    @Test
    void listPRComments_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/pull-requests/{prId}/comments", UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void listPRComments_afterAddingComment_returns200WithComment() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        Repo repo = seedRepo(projectId, ownerId);
        PullRequest pr = seedPR(repo.getId(), 1, PRStatus.OPEN);

        // Add a comment first
        AddPRCommentRequest request = new AddPRCommentRequest();
        request.setContent("Needs work");
        mockMvc.perform(post("/pull-requests/{prId}/comments", pr.getId())
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isCreated());

        // Then list
        mockMvc.perform(get("/pull-requests/{prId}/comments", pr.getId())
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].content").value("Needs work"));
    }
}
