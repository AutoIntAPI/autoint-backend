package io.autoint.controller;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.enums.InvitationStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.model.dto.request.InviteUserRequest;
import io.autoint.model.dto.response.AcceptInvitationResponse;
import io.autoint.model.dto.response.InvitationDetailResponse;
import io.autoint.model.dto.response.InvitationResponse;

class InvitationControllerTest extends ControllerTestBase {

    @Test
    void inviteUser_validRequest_returns201() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        InviteUserRequest request = InviteUserRequest.builder()
            .email("user@example.com")
            .projectRole(ProjectRole.CONTRIBUTOR)
            .customMessage("Join")
            .build();

        InvitationResponse response = InvitationResponse.builder()
            .id(UUID.randomUUID())
            .email("user@example.com")
            .projectId(projectId)
            .projectRole(ProjectRole.CONTRIBUTOR)
            .invitedBy("tester")
            .createdAt(LocalDateTime.parse("2024-01-01T00:00:00"))
            .expiresAt(LocalDateTime.parse("2024-01-08T00:00:00"))
            .status(InvitationStatus.PENDING)
            .build();

        given(invitationService.inviteUser(eq(callerId), eq(projectId), any(InviteUserRequest.class)))
            .willReturn(response);

        mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(response.getId().toString()))
            .andExpect(jsonPath("$.email").value("user@example.com"));
    }

    @Test
    void inviteUser_invalidEmail_returns400() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        InviteUserRequest request = InviteUserRequest.builder()
            .email("not-email")
            .projectRole(ProjectRole.CONTRIBUTOR)
            .build();

        var actions = mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/invitations")
            .andExpect(jsonPath("$.message", containsString("email")));
    }

    @Test
    void listPendingInvitations_validRequest_returns200() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        InvitationResponse response = InvitationResponse.builder()
            .id(UUID.randomUUID())
            .email("user@example.com")
            .projectId(projectId)
            .projectRole(ProjectRole.VIEWER)
            .invitedBy("tester")
            .createdAt(LocalDateTime.parse("2024-01-01T00:00:00"))
            .expiresAt(LocalDateTime.parse("2024-01-08T00:00:00"))
            .status(InvitationStatus.PENDING)
            .build();

        given(invitationService.listPendingInvitations(eq(callerId), eq(projectId)))
            .willReturn(List.of(response));

        mockMvc.perform(get("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(response.getId().toString()))
            .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void getInvitationById_validRequest_returns200() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID invitationId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        InvitationDetailResponse response = InvitationDetailResponse.builder()
            .id(invitationId)
            .email("user@example.com")
            .projectId(UUID.randomUUID())
            .projectName("Project")
            .projectRole(ProjectRole.ADMIN)
            .invitedBy("tester")
            .createdAt(LocalDateTime.parse("2024-01-01T00:00:00"))
            .expiresAt(LocalDateTime.parse("2024-01-08T00:00:00"))
            .status(InvitationStatus.PENDING)
            .build();

        given(invitationService.getInvitationById(eq(callerId), eq(invitationId))).willReturn(response);

        mockMvc.perform(get("/invitations/{invitationId}", invitationId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(invitationId.toString()))
            .andExpect(jsonPath("$.projectName").value("Project"));
    }

    @Test
    void revokeInvitation_validRequest_returns204() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID invitationId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        mockMvc.perform(delete("/invitations/{invitationId}", invitationId)
                .with(bearerToken(token)))
            .andExpect(status().isNoContent());
    }

    @Test
    void resendInvitation_validRequest_returns200() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID invitationId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        InvitationResponse response = InvitationResponse.builder()
            .id(invitationId)
            .email("user@example.com")
            .projectId(UUID.randomUUID())
            .projectRole(ProjectRole.VIEWER)
            .invitedBy("tester")
            .createdAt(LocalDateTime.parse("2024-01-01T00:00:00"))
            .expiresAt(LocalDateTime.parse("2024-01-08T00:00:00"))
            .status(InvitationStatus.PENDING)
            .build();

        given(invitationService.resendInvitation(eq(callerId), eq(invitationId))).willReturn(response);

        mockMvc.perform(post("/invitations/{invitationId}/resend", invitationId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(invitationId.toString()))
            .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void validateInvitation_publicEndpoint_returns200() throws Exception {
        UUID invitationId = UUID.randomUUID();

        InvitationDetailResponse response = InvitationDetailResponse.builder()
            .id(invitationId)
            .email("user@example.com")
            .projectId(UUID.randomUUID())
            .projectName("Project")
            .projectRole(ProjectRole.CONTRIBUTOR)
            .invitedBy("tester")
            .createdAt(LocalDateTime.parse("2024-01-01T00:00:00"))
            .expiresAt(LocalDateTime.parse("2024-01-08T00:00:00"))
            .status(InvitationStatus.PENDING)
            .build();

        given(invitationService.validateInvitation(eq(invitationId), eq("token"))).willReturn(response);

        mockMvc.perform(post("/invitations/{invitationId}/validate", invitationId)
                .param("token", "token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(invitationId.toString()));
    }

    @Test
    void applyInvitation_unauthenticated_returns403() throws Exception {
        UUID invitationId = UUID.randomUUID();

        mockMvc.perform(post("/invitations/{invitationId}/apply", invitationId)
                .param("token", "token"))
            .andExpect(status().isForbidden());
    }

    @Test
    void applyInvitation_validRequest_returns200() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID invitationId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        AcceptInvitationResponse response = AcceptInvitationResponse.builder()
            .userId(callerId)
            .accessToken("access")
            .refreshToken("refresh")
            .build();

        given(invitationService.applyInvitation(eq(invitationId), eq("token"), eq(callerId)))
            .willReturn(response);

        mockMvc.perform(post("/invitations/{invitationId}/apply", invitationId)
                .param("token", "token")
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(callerId.toString()))
            .andExpect(jsonPath("$.accessToken").value("access"));
    }
}
