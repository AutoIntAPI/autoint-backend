package io.autoint.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import io.autoint.enums.InvitationStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.integration.support.IntegrationTestBase;
import io.autoint.model.dto.request.AddProjectMemberRequest;
import io.autoint.model.dto.request.InviteUserRequest;

class InvitationFlowIT extends IntegrationTestBase {

    @Test
    void inviteAcceptDuplicateAndAuthorization_flowWorks() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String contributorToken = registerAndLogin("contributor", "password");
        String inviteeToken = registerAndLogin("invitee", "password");

        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("contributor@test.com")
                    .role(ProjectRole.CONTRIBUTOR)
                    .build())))
            .andExpect(status().isCreated());

        InviteUserRequest inviteRequest = InviteUserRequest.builder()
            .email("invitee@test.com")
            .projectRole(ProjectRole.CONTRIBUTOR)
            .customMessage("Welcome aboard")
            .build();

        var inviteResult = mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(inviteRequest)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.email").value("invitee@test.com"))
            .andReturn();

        verify(emailService, times(1)).sendInvitationEmail(
            eq("invitee@test.com"),
            contains("/invitations/"),
            eq("Welcome aboard"));

        UUID invitationId = UUID.fromString(objectMapper.readTree(inviteResult.getResponse().getContentAsString())
            .get("id").asText());
        String invitationToken = invitationRepository.findById(invitationId).orElseThrow().getToken();

        assertThat(invitationRepository.findByProjectIdAndEmail(projectId, "invitee@test.com")).isPresent();
        assertThat(invitationRepository.findByProjectIdAndEmail(projectId, "invitee@test.com").orElseThrow().getStatus())
            .isEqualTo(InvitationStatus.PENDING);

        mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(inviteRequest)))
            .andExpect(status().isConflict());

        mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(contributorToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("another@test.com")
                    .projectRole(ProjectRole.CONTRIBUTOR)
                    .build())))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/invitations/{invitationId}/apply", invitationId)
                .with(bearerToken(inviteeToken))
                .param("token", invitationToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").exists());

        assertThat(projectMemberRepository.existsByProject_IdAndUser_Id(
            projectId,
            userRepository.findByEmail("invitee@test.com").orElseThrow().getId())).isTrue();

        mockMvc.perform(post("/invitations/{invitationId}/apply", invitationId)
                .with(bearerToken(inviteeToken))
                .param("token", invitationToken))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/invitations/{invitationId}/apply", UUID.randomUUID())
                .with(bearerToken(inviteeToken))
                .param("token", invitationToken))
            .andExpect(status().isForbidden());
    }

    // ── Negative path tests ───────────────────────────────────────────────────

    @Test
    void invite_unauthenticated_returnsUnauthorized() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("someone@test.com")
                    .projectRole(ProjectRole.VIEWER)
                    .build())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void invite_unknownProject_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");

        mockMvc.perform(post("/projects/{projectId}/invitations", UUID.randomUUID())
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("someone@test.com")
                    .projectRole(ProjectRole.VIEWER)
                    .build())))
            .andExpect(status().isForbidden());
    }

    @Test
    void invite_invalidEmail_returnsBadRequest() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        var actions = mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("not-an-email")
                    .projectRole(ProjectRole.VIEWER)
                    .build())));
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/invitations");
    }

    @Test
    void accept_wrongQueryToken_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("invitee", "password");
        String inviteeToken = loginAndGetTokens("invitee", "password").getAccessToken();
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        var inviteResult = mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("invitee@test.com")
                    .projectRole(ProjectRole.VIEWER)
                    .build())))
            .andExpect(status().isCreated())
            .andReturn();

        UUID invitationId = UUID.fromString(objectMapper.readTree(
            inviteResult.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/invitations/{invitationId}/apply", invitationId)
                .with(bearerToken(inviteeToken))
                .param("token", "wrong-token"))
            .andExpect(status().isForbidden());
    }

    @Test
    void accept_expiredInvitation_returnsBadRequest() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("invitee", "password");
        String inviteeToken = loginAndGetTokens("invitee", "password").getAccessToken();
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        var inviteResult = mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("invitee@test.com")
                    .projectRole(ProjectRole.VIEWER)
                    .build())))
            .andExpect(status().isCreated())
            .andReturn();

        UUID invitationId = UUID.fromString(objectMapper.readTree(
            inviteResult.getResponse().getContentAsString()).get("id").asText());
        String invitationToken = invitationRepository.findById(invitationId).orElseThrow().getToken();

        // Backdating expiry so the invitation is already expired
        invitationRepository.findById(invitationId).ifPresent(inv -> {
            inv.setExpiresAt(LocalDateTime.now().minusHours(1));
            invitationRepository.saveAndFlush(inv);
        });

        var actions = mockMvc.perform(post("/invitations/{invitationId}/apply", invitationId)
                .with(bearerToken(inviteeToken))
                .param("token", invitationToken));
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/invitations/" + invitationId + "/apply");
    }

    @Test
    void accept_unauthenticated_returnsUnauthorized() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        var inviteResult = mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("someone@test.com")
                    .projectRole(ProjectRole.VIEWER)
                    .build())))
            .andExpect(status().isCreated())
            .andReturn();

        UUID invitationId = UUID.fromString(objectMapper.readTree(
            inviteResult.getResponse().getContentAsString()).get("id").asText());
        String invitationToken = invitationRepository.findById(invitationId).orElseThrow().getToken();

        mockMvc.perform(post("/invitations/{invitationId}/apply", invitationId)
                .param("token", invitationToken))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void accept_differentUser_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("invitee", "password");
        String otherToken = registerAndLogin("other", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        var inviteResult = mockMvc.perform(post("/projects/{projectId}/invitations", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(InviteUserRequest.builder()
                    .email("invitee@test.com")
                    .projectRole(ProjectRole.VIEWER)
                    .build())))
            .andExpect(status().isCreated())
            .andReturn();

        UUID invitationId = UUID.fromString(objectMapper.readTree(
            inviteResult.getResponse().getContentAsString()).get("id").asText());
        String invitationToken = invitationRepository.findById(invitationId).orElseThrow().getToken();

        // 'other' user tries to accept an invitation meant for 'invitee'
        mockMvc.perform(post("/invitations/{invitationId}/apply", invitationId)
                .with(bearerToken(otherToken))
                .param("token", invitationToken))
            .andExpect(status().isForbidden());
    }
}
