package io.autoint.controller;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import io.autoint.enums.Severity;
import io.autoint.exception.ForbiddenException;
import io.autoint.model.dto.request.AddPRCommentRequest;
import io.autoint.model.dto.request.AnalyzePRRequest;
import io.autoint.model.dto.request.ApprovePRRequest;
import io.autoint.model.dto.request.BlockPRRequest;
import io.autoint.model.dto.request.PRListParams;
import io.autoint.model.dto.response.AnalysisStatusResponse;
import io.autoint.model.dto.response.AnalyzeQueuedResponse;
import io.autoint.model.dto.response.PRApprovalResponse;
import io.autoint.model.dto.response.PRCommentResponse;
import io.autoint.model.dto.response.PullRequestDetailResponse;
import io.autoint.model.dto.response.PullRequestSummaryResponse;

class PullRequestControllerTest extends ControllerTestBase {

    @Test
    void listPullRequests_withFilters_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID repoId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        PullRequestSummaryResponse summary = PullRequestSummaryResponse.builder()
            .id(UUID.randomUUID())
            .prNumber(7)
            .title("Fix")
            .author("alice")
            .status("OPEN")
            .analysisStatus("COMPLETED")
            .breakingChangesCount(0)
            .highestSeverity("LOW")
            .createdAt(Instant.parse("2024-01-01T00:00:00Z"))
            .analyzedAt(Instant.parse("2024-01-02T00:00:00Z"))
            .build();

        given(pullRequestService.listPullRequests(eq(repoId), eq(userId), any(PRListParams.class)))
            .willReturn(List.of(summary));

        mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests", projectId, repoId)
                .param("status", "OPEN")
                .param("author", "alice")
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(summary.getId().toString()))
            .andExpect(jsonPath("$[0].status").value("OPEN"));

        ArgumentCaptor<PRListParams> captor = ArgumentCaptor.forClass(PRListParams.class);
        org.mockito.Mockito.verify(pullRequestService).listPullRequests(eq(repoId), eq(userId), captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(PRStatus.OPEN);
        assertThat(captor.getValue().getAuthor()).isEqualTo("alice");
    }

    @Test
    void listPullRequests_invalidStatus_returns400() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID repoId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        var actions = mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests", projectId, repoId)
                .param("status", "INVALID")
                .with(bearerToken(token)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST,
            "/projects/" + projectId + "/repos/" + repoId + "/pull-requests")
            .andExpect(jsonPath("$.message", containsString("status")));
    }

    @Test
    void listPullRequests_unauthenticated_returns403() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID repoId = UUID.randomUUID();
        mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests", projectId, repoId))
            .andExpect(status().isForbidden());
    }

    @Test
    void getPullRequest_validRequest_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        PullRequestDetailResponse detail = PullRequestDetailResponse.builder()
            .id(prId)
            .repositoryId(UUID.randomUUID())
            .repositoryName("repo")
            .prNumber(7)
            .title("Fix")
            .description("Desc")
            .author("alice")
            .sourceBranch("feature")
            .targetBranch("main")
            .status("OPEN")
            .analysisStatus("COMPLETED")
            .analysisStartedAt(Instant.parse("2024-01-01T00:00:00Z"))
            .analysisCompletedAt(Instant.parse("2024-01-02T00:00:00Z"))
            .build();

        given(pullRequestService.getPullRequest(eq(prId), eq(userId))).willReturn(detail);

        mockMvc.perform(get("/pull-requests/{prId}", prId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(prId.toString()))
            .andExpect(jsonPath("$.title").value("Fix"));
    }

    @Test
    void getPullRequest_forbidden_returns403() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        willThrow(new ForbiddenException("No access"))
            .given(authorizationService)
            .requirePRAccess(eq(prId), eq(userId));

        var actions = mockMvc.perform(get("/pull-requests/{prId}", prId)
                .with(bearerToken(token)));

        assertErrorEnvelope(actions, HttpStatus.FORBIDDEN, "/pull-requests/" + prId)
            .andExpect(jsonPath("$.message", containsString("No access")));
    }

    @Test
    void analyzePullRequest_validRequest_returns202() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        AnalyzePRRequest request = new AnalyzePRRequest();
        request.setForceReanalyze(true);

        AnalyzeQueuedResponse response = AnalyzeQueuedResponse.builder()
            .message("Queued")
            .analysisJobId(UUID.randomUUID())
            .estimatedCompletionTime(Instant.parse("2024-01-01T00:05:00Z"))
            .build();

        given(pullRequestService.analyzePullRequest(eq(prId), eq(userId), any(AnalyzePRRequest.class)))
            .willReturn(response);

        mockMvc.perform(post("/pull-requests/{prId}/analyze", prId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.message").value("Queued"));
    }

    @Test
    void getAnalysisStatus_validRequest_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        AnalysisStatusResponse response = AnalysisStatusResponse.builder()
            .status(AnalysisStatus.IN_PROGRESS.name())
            .progress(40)
            .currentStep("Parsing")
            .startedAt(Instant.parse("2024-01-01T00:00:00Z"))
            .estimatedCompletion(Instant.parse("2024-01-01T00:10:00Z"))
            .build();

        given(pullRequestService.getAnalysisStatus(eq(prId), eq(userId))).willReturn(response);

        mockMvc.perform(get("/pull-requests/{prId}/analysis/status", prId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    @Test
    void approvePullRequest_invalidRequest_returns400() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        ApprovePRRequest request = new ApprovePRRequest();

        var actions = mockMvc.perform(post("/pull-requests/{prId}/approve", prId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/pull-requests/" + prId + "/approve")
            .andExpect(jsonPath("$.message", containsString("acknowledgeBreakingChanges")));
    }

    @Test
    void approvePullRequest_validRequest_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        ApprovePRRequest request = new ApprovePRRequest();
        request.setAcknowledgeBreakingChanges(true);

        PRApprovalResponse response = PRApprovalResponse.builder()
            .message("Approved")
            .approvedBy("tester")
            .approvedAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(pullRequestService.approvePullRequest(eq(prId), eq(userId), any(ApprovePRRequest.class)))
            .willReturn(response);

        mockMvc.perform(post("/pull-requests/{prId}/approve", prId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Approved"));
    }

    @Test
    void blockPullRequest_invalidRequest_returns400() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        BlockPRRequest request = new BlockPRRequest();
        request.setReason(" ");

        var actions = mockMvc.perform(post("/pull-requests/{prId}/block", prId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/pull-requests/" + prId + "/block")
            .andExpect(jsonPath("$.message", containsString("reason")));
    }

    @Test
    void blockPullRequest_validRequest_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        BlockPRRequest request = new BlockPRRequest();
        request.setReason("Nope");

        mockMvc.perform(post("/pull-requests/{prId}/block", prId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Pull request blocked successfully."));
    }

    @Test
    void addPRComment_invalidRequest_returns400() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        AddPRCommentRequest request = new AddPRCommentRequest();
        request.setContent(" ");

        var actions = mockMvc.perform(post("/pull-requests/{prId}/comments", prId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/pull-requests/" + prId + "/comments")
            .andExpect(jsonPath("$.message", containsString("content")));
    }

    @Test
    void addPRComment_validRequest_returns201() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        AddPRCommentRequest request = new AddPRCommentRequest();
        request.setContent("LGTM");

        PRCommentResponse response = PRCommentResponse.builder()
            .commentId(UUID.randomUUID())
            .content("LGTM")
            .authorId(userId)
            .createdAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(pullRequestService.addComment(eq(prId), eq(userId), any(AddPRCommentRequest.class)))
            .willReturn(response);

        mockMvc.perform(post("/pull-requests/{prId}/comments", prId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.commentId").value(response.getCommentId().toString()))
            .andExpect(jsonPath("$.content").value("LGTM"));
    }

    @Test
    void listPRComments_validRequest_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        PRCommentResponse response = PRCommentResponse.builder()
            .commentId(UUID.randomUUID())
            .content("LGTM")
            .authorId(userId)
            .createdAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(pullRequestService.listComments(eq(prId), eq(userId))).willReturn(List.of(response));

        mockMvc.perform(get("/pull-requests/{prId}/comments", prId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].commentId").value(response.getCommentId().toString()));
    }

    @Test
    void listPullRequests_filterBySeverity_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID repoId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        given(pullRequestService.listPullRequests(eq(repoId), eq(userId), any(PRListParams.class)))
            .willReturn(List.of());

        mockMvc.perform(get("/projects/{projectId}/repos/{repositoryId}/pull-requests", projectId, repoId)
                .param("severity", "HIGH")
                .with(bearerToken(token)))
            .andExpect(status().isOk());

        ArgumentCaptor<PRListParams> captor = ArgumentCaptor.forClass(PRListParams.class);
        org.mockito.Mockito.verify(pullRequestService).listPullRequests(eq(repoId), eq(userId), captor.capture());
        assertThat(captor.getValue().getSeverity()).isEqualTo(Severity.HIGH);
    }
}
