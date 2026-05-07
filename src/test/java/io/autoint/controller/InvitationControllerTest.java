package io.autoint.controller;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.enums.ProjectRole;
import io.autoint.model.dto.request.InviteUserRequest;

class InvitationControllerTest extends ControllerTestBase {

    // Helper: create org + project, return both ids
    private UUID[] setupOrgAndProject(String ownerToken) throws Exception {
        UUID orgId = createOrganization(ownerToken, "Test Org");
        UUID projectId = createProject(ownerToken, orgId, "Test Project");
        return new UUID[]{orgId, projectId};
    }

    // Helper: register an invitee user and create an invitation via the API.
    // registerAndLogin sets the user's email to username@test.com — we use that as the invite email.
    private UUID createInvitation(String ownerToken, UUID projectId, String username) throws Exception {
        registerAndLogin(username, "password");
        String email = username + "@test.com"; // set by registerAndLogin in ControllerTestBase

        InviteUserRequest request = InviteUserRequest.builder()
            .email(email)
            .projectRole(ProjectRole.CONTRIBUTOR)
            .build();

        String body = mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();

        return UUID.fromString(objectMapper.readTree(body).get("id").asText());
    }

    // ─── Invite User ─────────────────────────────────────────────────────────────

    @Test
    void inviteUser_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/projects/{projectId}/invitations", UUID.randomUUID())
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("user@example.com")
                    .projectRole(ProjectRole.CONTRIBUTOR)
                    .build())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void inviteUser_invalidEmail_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID[] ids = setupOrgAndProject(token);
        UUID projectId = ids[1];

        var actions = mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("not-an-email")
                    .projectRole(ProjectRole.CONTRIBUTOR)
                    .build())));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/invitations")
            .andExpect(jsonPath("$.message", containsString("email")));
    }

    @Test
    void inviteUser_missingRole_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID[] ids = setupOrgAndProject(token);
        UUID projectId = ids[1];

        var actions = mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("user@example.com")
                    // projectRole omitted
                    .build())));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/invitations");
    }

    @Test
    void inviteUser_validRequest_returns201() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID[] ids = setupOrgAndProject(ownerToken);
        UUID projectId = ids[1];

        // registerAndLogin sets email = invitee@test.com
        registerAndLogin("invitee", "password");

        mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("invitee@test.com")
                    .projectRole(ProjectRole.CONTRIBUTOR)
                    .build())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").exists())
            .andExpect(jsonPath("$.email").value("invitee@test.com"))
            .andExpect(jsonPath("$.status").value("PENDING"));
    }

    // ─── List Pending Invitations ─────────────────────────────────────────────────

    @Test
    void listPendingInvitations_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/projects/{projectId}/invitations", UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void listPendingInvitations_ownerCanList_returns200() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID[] ids = setupOrgAndProject(ownerToken);
        UUID projectId = ids[1];
        createInvitation(ownerToken, projectId, "invitee");

        mockMvc.perform(get("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].email").value("invitee@test.com"))
            .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    // ─── Get Invitation By ID ────────────────────────────────────────────────────

    @Test
    void getInvitationById_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/invitations/{invitationId}", UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void getInvitationById_ownerCanGet_returns200() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID[] ids = setupOrgAndProject(ownerToken);
        UUID projectId = ids[1];
        UUID invitationId = createInvitation(ownerToken, projectId, "invitee2");

        mockMvc.perform(get("/invitations/{invitationId}", invitationId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(invitationId.toString()))
            .andExpect(jsonPath("$.email").value("invitee2@test.com"));
    }

    @Test
    void getInvitationById_notFound_returns404() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID nonExistent = UUID.randomUUID();

        var actions = mockMvc.perform(get("/invitations/{invitationId}", nonExistent)
                .with(bearerToken(token)));

        assertErrorEnvelope(actions, HttpStatus.NOT_FOUND, "/invitations/" + nonExistent);
    }

    // ─── Revoke Invitation ───────────────────────────────────────────────────────

    @Test
    void revokeInvitation_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(delete("/invitations/{invitationId}", UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void revokeInvitation_ownerCanRevoke_returns204() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID[] ids = setupOrgAndProject(ownerToken);
        UUID projectId = ids[1];
        UUID invitationId = createInvitation(ownerToken, projectId, "revokeme");

        mockMvc.perform(delete("/invitations/{invitationId}", invitationId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isNoContent());
    }

    // ─── Resend Invitation ───────────────────────────────────────────────────────

    @Test
    void resendInvitation_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/invitations/{invitationId}/resend", UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void resendInvitation_ownerCanResend_returns200() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID[] ids = setupOrgAndProject(ownerToken);
        UUID projectId = ids[1];
        UUID invitationId = createInvitation(ownerToken, projectId, "resenduser");

        mockMvc.perform(post("/invitations/{invitationId}/resend", invitationId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(invitationId.toString()))
            .andExpect(jsonPath("$.status").value("PENDING"));
    }

    // ─── Validate Invitation ─────────────────────────────────────────────────────

    @Test
    void validateInvitation_publicEndpoint_notFoundForRandomId_returns404() throws Exception {
        UUID nonExistent = UUID.randomUUID();

        var actions = mockMvc.perform(post("/invitations/{invitationId}/validate", nonExistent)
                .param("token", "some-token"));

        // Public endpoint (no auth needed), but invitation doesn't exist
        actions.andExpect(status().is4xxClientError());
    }

    // ─── Apply Invitation ─────────────────────────────────────────────────────────

    @Test
    void applyInvitation_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/invitations/{invitationId}/apply", UUID.randomUUID())
                .param("token", "some-token"))
            .andExpect(status().isUnauthorized());
    }
}
