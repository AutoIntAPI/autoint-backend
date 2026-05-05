package io.autoint.controller;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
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
import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.exception.ForbiddenException;
import io.autoint.model.dto.request.AddProjectMemberRequest;
import io.autoint.model.dto.request.ProjectMemberListParams;
import io.autoint.model.dto.request.UpdateProjectMemberRoleRequest;
import io.autoint.model.dto.response.ProjectMemberActionResponse;
import io.autoint.model.dto.response.ProjectMemberSummaryResponse;

class ProjectMemberControllerTest extends ControllerTestBase {

    @Test
    void listProjectMembers_withParams_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        ProjectMemberSummaryResponse response = ProjectMemberSummaryResponse.builder()
            .userId(UUID.randomUUID())
            .email("member@example.com")
            .fullName("Member")
            .projectRole("ADMIN")
            .status("ACTIVE")
            .joinedAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(projectMemberService.listMembers(eq(projectId), eq(userId), any(ProjectMemberListParams.class)))
            .willReturn(List.of(response));

        mockMvc.perform(get("/projects/{projectId}/members", projectId)
                .param("role", "ADMIN")
                .param("status", "ACTIVE")
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].email").value("member@example.com"))
            .andExpect(jsonPath("$[0].projectRole").value("ADMIN"));

        ArgumentCaptor<ProjectMemberListParams> captor =
            ArgumentCaptor.forClass(ProjectMemberListParams.class);
        org.mockito.Mockito.verify(projectMemberService).listMembers(eq(projectId), eq(userId), captor.capture());
        assertThat(captor.getValue().getRole()).isEqualTo(ProjectRole.ADMIN);
        assertThat(captor.getValue().getStatus()).isEqualTo(ProjectMemberStatus.ACTIVE);
    }

    @Test
    void listProjectMembers_unauthenticated_returns403() throws Exception {
        UUID projectId = UUID.randomUUID();
        mockMvc.perform(get("/projects/{projectId}/members", projectId))
            .andExpect(status().isForbidden());
    }

    @Test
    void addProjectMember_validRequest_returns201() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        AddProjectMemberRequest request = AddProjectMemberRequest.builder()
            .email("new@example.com")
            .role(ProjectRole.CONTRIBUTOR)
            .build();

        ProjectMemberActionResponse response = ProjectMemberActionResponse.builder()
            .memberId(UUID.randomUUID())
            .projectId(projectId)
            .userId(UUID.randomUUID())
            .email("new@example.com")
            .projectRole("CONTRIBUTOR")
            .status("INVITED")
            .build();

        given(projectMemberService.addMember(eq(projectId), eq(userId), any(AddProjectMemberRequest.class)))
            .willReturn(response);

        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.projectId").value(projectId.toString()))
            .andExpect(jsonPath("$.projectRole").value("CONTRIBUTOR"));
    }

    @Test
    void addProjectMember_invalidEmail_returns400() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        AddProjectMemberRequest request = AddProjectMemberRequest.builder()
            .email(" ")
            .role(ProjectRole.ADMIN)
            .build();

        var actions = mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/members")
            .andExpect(jsonPath("$.message", containsString("email")));
    }

    @Test
    void updateProjectMemberRole_invalidRole_returns400() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        UpdateProjectMemberRoleRequest request = UpdateProjectMemberRoleRequest.builder()
            .role(ProjectRole.OWNER)
            .build();

        var actions = mockMvc.perform(patch("/projects/{projectId}/members/{userId}", projectId, memberId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST,
            "/projects/" + projectId + "/members/" + memberId)
            .andExpect(jsonPath("$.message", containsString("role")));
    }

    @Test
    void updateProjectMemberRole_forbidden_returns403() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        UpdateProjectMemberRoleRequest request = UpdateProjectMemberRoleRequest.builder()
            .role(ProjectRole.ADMIN)
            .build();

        willThrow(new ForbiddenException("Not allowed"))
            .given(projectMemberService)
            .updateMemberRole(eq(projectId), eq(userId), eq(memberId), any(UpdateProjectMemberRoleRequest.class));

        var actions = mockMvc.perform(patch("/projects/{projectId}/members/{userId}", projectId, memberId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.FORBIDDEN,
            "/projects/" + projectId + "/members/" + memberId)
            .andExpect(jsonPath("$.message", containsString("Not allowed")));
    }

    @Test
    void removeProjectMember_validRequest_returns204() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        mockMvc.perform(delete("/projects/{projectId}/members/{userId}", projectId, memberId)
                .with(bearerToken(token)))
            .andExpect(status().isNoContent());
    }
}
