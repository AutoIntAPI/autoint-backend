package io.autoint.intergration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.BreakingChangeType;
import io.autoint.enums.PRStatus;
import io.autoint.enums.RepoProvider;
import io.autoint.enums.Severity;
import io.autoint.model.dto.request.AddPRCommentRequest;
import io.autoint.model.dto.request.AnalyzePRRequest;
import io.autoint.model.dto.request.ApprovePRRequest;
import io.autoint.model.dto.request.BlockPRRequest;
import io.autoint.model.dto.request.CreateOrganizationRequest;
import io.autoint.model.dto.request.CreateProjectRequest;
import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.enums.RepoStatus;
import io.autoint.enums.WebhookStatus;
import io.autoint.model.entity.BreakingChange;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.ProjectRepo;
import io.autoint.model.entity.PullRequest;
import io.autoint.model.entity.Repo;
import io.autoint.model.entity.User;
import io.autoint.enums.UserRoleName;
import io.autoint.repository.BreakingChangeRepository;
import io.autoint.repository.OrganizationMemberRepository;
import io.autoint.repository.OrganizationRepository;
import io.autoint.repository.PRCommentRepository;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.ProjectRepoRepository;
import io.autoint.repository.ProjectRepository;
import io.autoint.repository.PullRequestRepository;
import io.autoint.repository.RepoRepository;
import io.autoint.repository.UserRepository;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RepoPullRequestIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationMemberRepository organizationMemberRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private ProjectMemberRepository projectMemberRepository;
    @Autowired private RepoRepository repoRepository;
    @Autowired private ProjectRepoRepository projectRepoRepository;
    @Autowired private PullRequestRepository pullRequestRepository;
    @Autowired private BreakingChangeRepository breakingChangeRepository;
    @Autowired private PRCommentRepository prCommentRepository;

    @BeforeEach
    void cleanDatabase() {
        prCommentRepository.deleteAll();
        breakingChangeRepository.deleteAll();
        pullRequestRepository.deleteAll();
        projectRepoRepository.deleteAll();
        projectMemberRepository.deleteAll();
        projectRepository.deleteAll();
        repoRepository.deleteAll();
        organizationMemberRepository.deleteAll();
        organizationRepository.deleteAll();
        userRepository.deleteAll();
    }

    // ─────────────────────────────────────────────────────────────────
    // PULL REQUEST LIST
    // ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("PR-LIST-01: List PRs for a repo returns all saved PRs")
    void shouldListAllPullRequestsForRepo() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");

        seedPullRequest(repoId, 1, "Fix bug", PRStatus.OPEN);
        seedPullRequest(repoId, 2, "Add feature", PRStatus.MERGED);

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}/pull-requests", projectId, repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("PR-LIST-02: ISP - Filter by status=OPEN returns only open PRs")
    void shouldFilterPullRequestsByStatusOpen() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");

        seedPullRequest(repoId, 1, "Open PR", PRStatus.OPEN);
        seedPullRequest(repoId, 2, "Merged PR", PRStatus.MERGED);
        seedPullRequest(repoId, 3, "Closed PR", PRStatus.CLOSED);

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}/pull-requests", projectId, repoId)
                        .header("Authorization", "Bearer " + token)
                        .param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("OPEN"));
    }

    @Test
    @DisplayName("PR-LIST-03: ISP - Filter by analysisStatus=COMPLETED")
    void shouldFilterPullRequestsByAnalysisStatus() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");

        seedPullRequest(repoId, 1, "Analyzed PR", PRStatus.OPEN, AnalysisStatus.COMPLETED);
        seedPullRequest(repoId, 2, "Pending PR", PRStatus.OPEN, AnalysisStatus.PENDING);

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}/pull-requests", projectId, repoId)
                        .header("Authorization", "Bearer " + token)
                        .param("analysisStatus", "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].analysisStatus").value("COMPLETED"));
    }

    @Test
    @DisplayName("PR-LIST-04: ISP - Filter by author exact match")
    void shouldFilterPullRequestsByAuthor() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");

        seedPullRequest(repoId, 1, "PR by alice", PRStatus.OPEN, AnalysisStatus.PENDING, "alice");
        seedPullRequest(repoId, 2, "PR by bob", PRStatus.OPEN, AnalysisStatus.PENDING, "bob");

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}/pull-requests", projectId, repoId)
                        .header("Authorization", "Bearer " + token)
                        .param("author", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].author").value("alice"));
    }

    @Test
    @DisplayName("PR-LIST-05: ISP - Filter by author case-insensitive")
    void shouldFilterByAuthorCaseInsensitive() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");

        seedPullRequest(repoId, 1, "PR by Alice", PRStatus.OPEN, AnalysisStatus.PENDING, "Alice");

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}/pull-requests", projectId, repoId)
                        .header("Authorization", "Bearer " + token)
                        .param("author", "ALICE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("PR-LIST-06: ISP - Filter by hasBreakingChanges=true")
    void shouldFilterByHasBreakingChanges() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");

        PullRequest prWithBC = seedPullRequest(repoId, 1, "PR with BC", PRStatus.OPEN);
        seedPullRequest(repoId, 2, "PR without BC", PRStatus.OPEN);
        seedBreakingChange(prWithBC, Severity.HIGH);

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}/pull-requests", projectId, repoId)
                        .header("Authorization", "Bearer " + token)
                        .param("hasBreakingChanges", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].breakingChangesCount").value(1));
    }

    @Test
    @DisplayName("PR-LIST-07: ISP - Filter by severity=CRITICAL")
    void shouldFilterBySeverity() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");

        PullRequest prCritical = seedPullRequest(repoId, 1, "Critical PR", PRStatus.OPEN);
        PullRequest prLow = seedPullRequest(repoId, 2, "Low PR", PRStatus.OPEN);
        seedBreakingChange(prCritical, Severity.CRITICAL);
        seedBreakingChange(prLow, Severity.LOW);

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}/pull-requests", projectId, repoId)
                        .header("Authorization", "Bearer " + token)
                        .param("severity", "CRITICAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].highestSeverity").value("CRITICAL"));
    }

    @Test
    @DisplayName("PR-LIST-08: ISP - Empty repo returns empty list, not 404")
    void shouldReturnEmptyListForRepoWithNoPRs() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}/pull-requests", projectId, repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("PR-LIST-09: ISP - Unknown repoId returns 404")
    void shouldReturn404ForUnknownRepo() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}/pull-requests",
                        projectId, UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PR-LIST-10: ISP - Unauthenticated request returns 403")
    void shouldReturn403WhenNotAuthenticated() throws Exception {
        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}/pull-requests",
                        UUID.randomUUID(), UUID.randomUUID()))
                .andExpect(status().isForbidden());
    }

    // ─────────────────────────────────────────────────────────────────
    // PULL REQUEST DETAIL
    // ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("PR-GET-01: Get PR by ID returns expected fields")
    void shouldGetPullRequestById() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");

        PullRequest pr = seedPullRequest(repoId, 42, "My PR", PRStatus.OPEN);

        mockMvc.perform(get("/pull-requests/{prId}", pr.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(pr.getId().toString()))
                .andExpect(jsonPath("$.prNumber").value(42))
                .andExpect(jsonPath("$.title").value("My PR"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.repositoryId").exists())
                .andExpect(jsonPath("$.repositoryName").exists())
                .andExpect(jsonPath("$.breakingChanges").isArray())
                .andExpect(jsonPath("$.dependencyImpact").exists())
                .andExpect(jsonPath("$.llmAnalysis").exists());
    }

    @Test
    @DisplayName("PR-GET-02: ISP - Unknown PR ID returns 404")
    void shouldReturn404ForUnknownPR() throws Exception {
        String token = registerAndLogin("owner", "password");
        mockMvc.perform(get("/pull-requests/{prId}", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    // ─────────────────────────────────────────────────────────────────
    // ANALYZE
    // ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("PR-ANALYZE-01: Queuing analysis returns 202 with jobId")
    void shouldQueueAnalysisAndReturn202() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        mockMvc.perform(post("/pull-requests/{prId}/analyze", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.analysisJobId").exists())
                .andExpect(jsonPath("$.estimatedCompletionTime").exists());
    }

    @Test
    @DisplayName("PR-ANALYZE-02: ISP - Re-queue already IN_PROGRESS without forceReanalyze returns 409")
    void shouldRejectAnalysisIfAlreadyInProgress() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN, AnalysisStatus.IN_PROGRESS);

        mockMvc.perform(post("/pull-requests/{prId}/analyze", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("PR-ANALYZE-03: ISP - forceReanalyze=true overrides IN_PROGRESS and returns 202")
    void shouldForceReanalyzeEvenIfInProgress() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN, AnalysisStatus.IN_PROGRESS);

        AnalyzePRRequest req = new AnalyzePRRequest();
        req.setForceReanalyze(true);

        mockMvc.perform(post("/pull-requests/{prId}/analyze", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.analysisJobId").exists());
    }

    @Test
    @DisplayName("PR-ANALYZE-04: ISP - Get analysis status returns progress field")
    void shouldReturnAnalysisStatus() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN, AnalysisStatus.COMPLETED);

        mockMvc.perform(get("/pull-requests/{prId}/analysis/status", pr.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.progress").value(100));
    }

    // ─────────────────────────────────────────────────────────────────
    // APPROVE
    // ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("PR-APPROVE-01: Admin can approve PR without breaking changes")
    void shouldApproveWithNoBreakingChanges() throws Exception {
        String token = registerAndLoginAsAdmin("admin", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        ApprovePRRequest req = new ApprovePRRequest();
        req.setAcknowledgeBreakingChanges(false);
        req.setComment("Looks good");

        mockMvc.perform(post("/pull-requests/{prId}/approve", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.approvedBy").exists())
                .andExpect(jsonPath("$.approvedAt").exists());
    }

    @Test
    @DisplayName("PR-APPROVE-02: ISP - Approve PR with breaking changes without acknowledgment returns 422")
    void shouldRejectApprovalIfBreakingChangesNotAcknowledged() throws Exception {
        String token = registerAndLoginAsAdmin("admin", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);
        seedBreakingChange(pr, Severity.HIGH);

        ApprovePRRequest req = new ApprovePRRequest();
        req.setAcknowledgeBreakingChanges(false);

        mockMvc.perform(post("/pull-requests/{prId}/approve", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("PR-APPROVE-03: ISP - Approve PR with breaking changes with acknowledgment=true succeeds")
    void shouldApproveWithBreakingChangesWhenAcknowledged() throws Exception {
        String token = registerAndLoginAsAdmin("admin", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);
        seedBreakingChange(pr, Severity.CRITICAL);

        ApprovePRRequest req = new ApprovePRRequest();
        req.setAcknowledgeBreakingChanges(true);

        mockMvc.perform(post("/pull-requests/{prId}/approve", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("PR-APPROVE-04: ISP - Non-admin cannot approve PR, returns 403")
    void shouldRejectApprovalFromNonAdmin() throws Exception {
        String adminToken = registerAndLoginAsAdmin("admin", "password");
        UUID orgId = createOrganization(adminToken, "Org");
        UUID projectId = createProject(adminToken, orgId, "Project");
        UUID repoId = connectRepo(adminToken, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        String userToken = registerAndLogin("regular", "password");

        ApprovePRRequest req = new ApprovePRRequest();
        req.setAcknowledgeBreakingChanges(false);

        mockMvc.perform(post("/pull-requests/{prId}/approve", pr.getId())
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PR-APPROVE-05: ISP - Missing acknowledgeBreakingChanges field returns 400")
    void shouldRejectApprovalWithMissingAcknowledgmentField() throws Exception {
        String token = registerAndLoginAsAdmin("admin", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        mockMvc.perform(post("/pull-requests/{prId}/approve", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    // ─────────────────────────────────────────────────────────────────
    // BLOCK
    // ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("PR-BLOCK-01: Admin can block PR with a reason")
    void shouldBlockPullRequest() throws Exception {
        String token = registerAndLoginAsAdmin("admin", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        BlockPRRequest req = new BlockPRRequest();
        req.setReason("Security vulnerability detected");

        mockMvc.perform(post("/pull-requests/{prId}/block", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("PR-BLOCK-02: ISP - Block without reason returns 400")
    void shouldRejectBlockWithMissingReason() throws Exception {
        String token = registerAndLoginAsAdmin("admin", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        mockMvc.perform(post("/pull-requests/{prId}/block", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\": \"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PR-BLOCK-03: ISP - Non-admin cannot block PR")
    void shouldRejectBlockFromNonAdmin() throws Exception {
        String adminToken = registerAndLoginAsAdmin("admin", "password");
        UUID orgId = createOrganization(adminToken, "Org");
        UUID projectId = createProject(adminToken, orgId, "Project");
        UUID repoId = connectRepo(adminToken, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        String userToken = registerAndLogin("regular", "password");

        BlockPRRequest req = new BlockPRRequest();
        req.setReason("some reason");

        mockMvc.perform(post("/pull-requests/{prId}/block", pr.getId())
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    // ─────────────────────────────────────────────────────────────────
    // PR COMMENTS
    // ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("PR-COMMENT-01: Add comment to PR and verify it is persisted")
    void shouldAddCommentAndPersistIt() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        AddPRCommentRequest req = new AddPRCommentRequest();
        req.setContent("This PR looks good to me");

        mockMvc.perform(post("/pull-requests/{prId}/comments", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.commentId").exists())
                .andExpect(jsonPath("$.content").value("This PR looks good to me"))
                .andExpect(jsonPath("$.authorId").exists());

        // Verify comment was persisted in the database
        org.junit.jupiter.api.Assertions.assertEquals(1,
                prCommentRepository.findByPullRequestId(pr.getId()).size());
    }

    @Test
    @DisplayName("PR-COMMENT-02: ISP - Empty content returns 400")
    void shouldRejectEmptyComment() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        mockMvc.perform(post("/pull-requests/{prId}/comments", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\": \"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PR-COMMENT-03: BVA - Comment at max length (5000 chars) is accepted")
    void shouldAcceptCommentAtMaxLength() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        String maxContent = "a".repeat(5000);
        AddPRCommentRequest req = new AddPRCommentRequest();
        req.setContent(maxContent);

        mockMvc.perform(post("/pull-requests/{prId}/comments", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("PR-COMMENT-04: BVA - Comment exceeding max length (5001 chars) is rejected")
    void shouldRejectCommentExceedingMaxLength() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        String overMaxContent = "a".repeat(5001);
        AddPRCommentRequest req = new AddPRCommentRequest();
        req.setContent(overMaxContent);

        mockMvc.perform(post("/pull-requests/{prId}/comments", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PR-COMMENT-05: List comments returns them in ascending order")
    void shouldListCommentsInAscendingOrder() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);

        AddPRCommentRequest req1 = new AddPRCommentRequest();
        req1.setContent("First comment");
        AddPRCommentRequest req2 = new AddPRCommentRequest();
        req2.setContent("Second comment");

        mockMvc.perform(post("/pull-requests/{prId}/comments", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)));
        mockMvc.perform(post("/pull-requests/{prId}/comments", pr.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)));

        mockMvc.perform(get("/pull-requests/{prId}/comments", pr.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].content").value("First comment"))
                .andExpect(jsonPath("$[1].content").value("Second comment"));
    }

    @Test
    @DisplayName("PR-COMMENT-06: ISP - Comment on unknown PR returns 404")
    void shouldReturn404WhenCommentingOnUnknownPR() throws Exception {
        String token = registerAndLogin("owner", "password");

        AddPRCommentRequest req = new AddPRCommentRequest();
        req.setContent("comment");

        mockMvc.perform(post("/pull-requests/{prId}/comments", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isNotFound());
    }

    // ─────────────────────────────────────────────────────────────────
    // WEBHOOK
    // ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("WEBHOOK-01: Valid GitHub pull_request event creates a new PR")
    void shouldCreatePRFromGitHubWebhook() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        connectRepo(token, orgId, projectId, "owner/repo");

        Repo repo = repoRepository.findAll().stream()
                .filter(r -> r.getFullName().equals("owner/repo"))
                .findFirst().orElseThrow();

        String payload = githubPRPayload("owner/repo", 10, "New feature", "opened",
                "feature-branch", "main", "devuser");
        String signature = computeHmac(payload, repo.getWebhookSecret());

        mockMvc.perform(post("/webhooks/github")
                        .header("X-GitHub-Event", "pull_request")
                        .header("X-Hub-Signature-256", "sha256=" + signature)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk());

        org.junit.jupiter.api.Assertions.assertTrue(
                pullRequestRepository.existsByRepoIdAndPrNumber(repo.getId(), 10));
    }

    @Test
    @DisplayName("WEBHOOK-02: GitHub webhook with invalid signature returns 401")
    void shouldRejectWebhookWithInvalidSignature() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        connectRepo(token, orgId, projectId, "owner/repo");

        String payload = githubPRPayload("owner/repo", 11, "PR", "opened", "feat", "main", "user");

        mockMvc.perform(post("/webhooks/github")
                        .header("X-GitHub-Event", "pull_request")
                        .header("X-Hub-Signature-256", "sha256=invalidsignature")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("WEBHOOK-03: ISP - GitHub webhook with missing event header returns 400")
    void shouldRejectWebhookWithMissingEventHeader() throws Exception {
        mockMvc.perform(post("/webhooks/github")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("WEBHOOK-04: ISP - Non-pull_request event is ignored gracefully")
    void shouldIgnoreNonPullRequestGitHubEvent() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        connectRepo(token, orgId, projectId, "owner/repo");

        Repo repo = repoRepository.findAll().stream()
                .filter(r -> r.getFullName().equals("owner/repo"))
                .findFirst().orElseThrow();

        String payload = githubPRPayload("owner/repo", 12, "PR", "opened", "feat", "main", "user");
        String signature = computeHmac(payload, repo.getWebhookSecret());

        mockMvc.perform(post("/webhooks/github")
                        .header("X-GitHub-Event", "push")
                        .header("X-Hub-Signature-256", "sha256=" + signature)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk());

        org.junit.jupiter.api.Assertions.assertTrue(
                pullRequestRepository.findByRepoId(repo.getId()).isEmpty());
    }

    @Test
    @DisplayName("WEBHOOK-05: GitHub webhook closed+merged event sets PR status to MERGED")
    void shouldSetPRStatusToMergedOnMergedEvent() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        connectRepo(token, orgId, projectId, "owner/repo");

        Repo repo = repoRepository.findAll().stream()
                .filter(r -> r.getFullName().equals("owner/repo"))
                .findFirst().orElseThrow();

        String payload = githubMergedPRPayload("owner/repo", 13, "Merged PR", "main", "feature");
        String signature = computeHmac(payload, repo.getWebhookSecret());

        mockMvc.perform(post("/webhooks/github")
                        .header("X-GitHub-Event", "pull_request")
                        .header("X-Hub-Signature-256", "sha256=" + signature)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk());

        PullRequest saved = pullRequestRepository.findByRepoId(repo.getId()).stream()
                .filter(p -> p.getPrNumber() == 13).findFirst().orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(PRStatus.MERGED, saved.getStatus());
    }

    // ─────────────────────────────────────────────────────────────────
    // BREAKING CHANGES (seeded via DB — analysis not yet wired to LLM)
    // ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("BC-01: PR detail includes breaking changes with all fields")
    void shouldReturnBreakingChangesInPRDetail() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR with BC", PRStatus.OPEN);
        seedBreakingChange(pr, Severity.CRITICAL);

        mockMvc.perform(get("/pull-requests/{prId}", pr.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.breakingChanges.length()").value(1))
                .andExpect(jsonPath("$.breakingChanges[0].severity").value("CRITICAL"))
                .andExpect(jsonPath("$.breakingChanges[0].type").exists())
                .andExpect(jsonPath("$.breakingChanges[0].apiEndpoint").exists());
    }

    @Test
    @DisplayName("BC-02: ISP - PR summary shows correct breakingChangesCount and highestSeverity")
    void shouldShowBreakingChangesSummaryInList() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");
        UUID repoId = connectRepo(token, orgId, projectId, "owner/repo");
        PullRequest pr = seedPullRequest(repoId, 1, "PR", PRStatus.OPEN);
        seedBreakingChange(pr, Severity.LOW);
        seedBreakingChange(pr, Severity.CRITICAL);

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}/pull-requests", projectId, repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].breakingChangesCount").value(2))
                .andExpect(jsonPath("$[0].highestSeverity").value("CRITICAL"));
    }

    // ─────────────────────────────────────────────────────────────────
    // HELPERS
    // ─────────────────────────────────────────────────────────────────

    private String registerAndLogin(String username, String password) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest(username, password))));

        // Patch email so OrganizationMember.email (NOT NULL) is satisfied
        User user = userRepository.findByUsername(username).orElseThrow();
        user.setEmail(username + "@test.com");
        userRepository.save(user);

        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(username, password))))
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readTree(response).get("accessToken").asText();
    }

    private String registerAndLoginAsAdmin(String username, String password) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest(username, password))));

        User user = userRepository.findByUsername(username).orElseThrow();
        user.setEmail(username + "@test.com");
        // Use a mutable HashSet — Hibernate needs to track the @ElementCollection;
        // immutable Set.of() can cause issues. Include USER so @PreAuthorize("hasRole('USER')")
        // passes, and ADMIN so assertIsAdmin() passes.
        HashSet<UserRoleName> adminRoles = new HashSet<>();
        adminRoles.add(UserRoleName.USER);
        adminRoles.add(UserRoleName.ADMIN);
        user.setRoles(adminRoles);
        userRepository.save(user);

        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(username, password))))
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readTree(response).get("accessToken").asText();
    }

    private UUID createOrganization(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateOrganizationRequest.builder().name(name).build())))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(
                result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createProject(String token, UUID orgId, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder().name(name).isPublic(false).build())))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(
                result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID connectRepo(String token, UUID orgId, UUID projectId, String fullName) {
        // Seed directly — bypasses GitHub API call which is unavailable in tests
        Project project = projectRepository.findById(projectId).orElseThrow();
        User user = userRepository.findByUsername(extractUsernameFromToken(token)).orElseThrow();

        Repo repo = repoRepository.save(Repo.builder()
                .organizationId(orgId)
                .provider(RepoProvider.GITHUB)
                .name(fullName.contains("/") ? fullName.split("/")[1] : fullName)
                .fullName(fullName)
                .repositoryUrl("https://github.com/" + fullName)
                .accessToken("test-token")
                .webhookSecret(java.util.UUID.randomUUID().toString())
                .webhookUrl("http://localhost:8080/webhooks/github")
                .webhookStatus(WebhookStatus.ACTIVE)
                .status(RepoStatus.CONNECTED)
                .defaultBranch("main")
                .connectedBy(user.getId())
                .build());

        projectRepoRepository.save(ProjectRepo.builder()
                .project(project)
                .repo(repo)
                .linkedBy(user.getId())
                .linkedAt(java.time.Instant.now())
                .build());

        return repo.getId();
    }

    private String extractUsernameFromToken(String token) {
        // Decode JWT payload (base64) to extract the subject (username)
        String[] parts = token.split("\\.");
        String payload = new String(java.util.Base64.getUrlDecoder().decode(parts[1]));
        try {
            return objectMapper.readTree(payload).get("sub").asText();
        } catch (Exception e) {
            throw new RuntimeException("Failed to extract username from token", e);
        }
    }

    private PullRequest seedPullRequest(UUID repoId, int prNumber, String title, PRStatus status) {
        return seedPullRequest(repoId, prNumber, title, status, AnalysisStatus.PENDING, "testuser");
    }

    private PullRequest seedPullRequest(UUID repoId, int prNumber, String title,
                                        PRStatus status, AnalysisStatus analysisStatus) {
        return seedPullRequest(repoId, prNumber, title, status, analysisStatus, "testuser");
    }

    private PullRequest seedPullRequest(UUID repoId, int prNumber, String title,
                                        PRStatus status, AnalysisStatus analysisStatus, String author) {
        Repo repo = repoRepository.findById(repoId).orElseThrow();
        return pullRequestRepository.save(PullRequest.builder()
                .repo(repo)
                .prNumber(prNumber)
                .title(title)
                .author(author)
                .sourceBranch("feature-branch")
                .targetBranch("main")
                .status(status)
                .analysisStatus(analysisStatus)
                .build());
    }

    private BreakingChange seedBreakingChange(PullRequest pr, Severity severity) {
        return breakingChangeRepository.save(BreakingChange.builder()
                .pullRequest(pr)
                .type(BreakingChangeType.MAJOR)
                .severity(severity)
                .apiEndpoint("/api/v1/resource")
                .description("Removed required field")
                .recommendation("Add backward-compatible default")
                .build());
    }

    private String githubPRPayload(String fullName, int number, String title, String action,
                                   String sourceBranch, String targetBranch, String author) {
        return """
                {
                  "action": "%s",
                  "number": %d,
                  "pull_request": {
                    "title": "%s",
                    "user": { "login": "%s" },
                    "head": { "ref": "%s" },
                    "base": { "ref": "%s" },
                    "merged": false
                  },
                  "repository": { "full_name": "%s" }
                }
                """.formatted(action, number, title, author, sourceBranch, targetBranch, fullName);
    }

    private String githubMergedPRPayload(String fullName, int number, String title,
                                         String targetBranch, String sourceBranch) {
        return """
                {
                  "action": "closed",
                  "number": %d,
                  "pull_request": {
                    "title": "%s",
                    "user": { "login": "merger" },
                    "head": { "ref": "%s" },
                    "base": { "ref": "%s" },
                    "merged": true
                  },
                  "repository": { "full_name": "%s" }
                }
                """.formatted(number, title, sourceBranch, targetBranch, fullName);
    }

    private String computeHmac(String payload, String secret) throws Exception {
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(
                secret.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] hash = mac.doFinal(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return java.util.HexFormat.of().formatHex(hash);
    }
}
