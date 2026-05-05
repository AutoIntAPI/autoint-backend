package io.autoint.controller;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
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
import org.springframework.http.HttpStatus;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.enums.OrganizationMemberRole;
import io.autoint.model.dto.request.AddOrUpdateOrganizationMemberRequest;
import io.autoint.model.dto.response.OrganizationMemberResponse;

class OrganizationMemberControllerTest extends ControllerTestBase {

    @Test
    void listMembers_validRequest_returns200() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        OrganizationMemberResponse response = OrganizationMemberResponse.builder()
            .id(UUID.randomUUID())
            .userId(UUID.randomUUID())
            .role(OrganizationMemberRole.ADMIN)
            .invitedBy(callerId)
            .joinedAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(organizationMemberService.listMembers(eq(orgId), eq(callerId)))
            .willReturn(List.of(response));

        mockMvc.perform(get("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(response.getId().toString()))
            .andExpect(jsonPath("$[0].role").value("ADMIN"));
    }

    @Test
    void listMembers_unauthenticated_returns403() throws Exception {
        UUID orgId = UUID.randomUUID();
        mockMvc.perform(get("/organizations/{organizationId}/members", orgId))
            .andExpect(status().isForbidden());
    }

    @Test
    void addMember_invalidIdentifier_returns400() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        AddOrUpdateOrganizationMemberRequest request = AddOrUpdateOrganizationMemberRequest.builder()
            .role(OrganizationMemberRole.ADMIN)
            .build();

        var actions = mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/organizations/" + orgId + "/members")
            .andExpect(jsonPath("$.message", containsString("Either email or username")));
    }

    @Test
    void addMember_ownerRole_returns400() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        AddOrUpdateOrganizationMemberRequest request = AddOrUpdateOrganizationMemberRequest.builder()
            .email("user@example.com")
            .role(OrganizationMemberRole.OWNER)
            .build();

        var actions = mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/organizations/" + orgId + "/members")
            .andExpect(jsonPath("$.message", containsString("OWNER role cannot be assigned manually")));
    }

    @Test
    void addMember_validRequest_returns201() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        AddOrUpdateOrganizationMemberRequest request = AddOrUpdateOrganizationMemberRequest.builder()
            .email("user@example.com")
            .role(OrganizationMemberRole.MEMBER)
            .build();

        OrganizationMemberResponse response = OrganizationMemberResponse.builder()
            .id(UUID.randomUUID())
            .userId(UUID.randomUUID())
            .role(OrganizationMemberRole.MEMBER)
            .invitedBy(callerId)
            .joinedAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(organizationMemberService.addMember(eq(orgId), eq(callerId), any(AddOrUpdateOrganizationMemberRequest.class)))
            .willReturn(response);

        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(response.getId().toString()))
            .andExpect(jsonPath("$.role").value("MEMBER"));
    }

    @Test
    void updateMemberRole_invalidRole_returns400() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        AddOrUpdateOrganizationMemberRequest request = AddOrUpdateOrganizationMemberRequest.builder()
            .email("user@example.com")
            .role(OrganizationMemberRole.OWNER)
            .build();

        var actions = mockMvc.perform(patch("/organizations/{organizationId}/members/{userId}", orgId, userId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST,
            "/organizations/" + orgId + "/members/" + userId)
            .andExpect(jsonPath("$.message", containsString("OWNER role cannot be assigned manually")));
    }

    @Test
    void updateMemberRole_validRequest_returns200() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        AddOrUpdateOrganizationMemberRequest request = AddOrUpdateOrganizationMemberRequest.builder()
            .email("user@example.com")
            .role(OrganizationMemberRole.ADMIN)
            .build();

        OrganizationMemberResponse response = OrganizationMemberResponse.builder()
            .id(UUID.randomUUID())
            .userId(userId)
            .role(OrganizationMemberRole.ADMIN)
            .invitedBy(callerId)
            .joinedAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(organizationMemberService.updateMemberRole(eq(orgId), eq(callerId), eq(userId), any(AddOrUpdateOrganizationMemberRequest.class)))
            .willReturn(response);

        mockMvc.perform(patch("/organizations/{organizationId}/members/{userId}", orgId, userId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(response.getId().toString()))
            .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void removeMember_validRequest_returns204() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        mockMvc.perform(delete("/organizations/{organizationId}/members/{userId}", orgId, userId)
                .with(bearerToken(token)))
            .andExpect(status().isNoContent());
    }

    @Test
    void transferOwnership_validRequest_returns200() throws Exception {
        UUID callerId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(callerId, "member");

        OrganizationMemberResponse response = OrganizationMemberResponse.builder()
            .id(UUID.randomUUID())
            .userId(userId)
            .role(OrganizationMemberRole.OWNER)
            .invitedBy(callerId)
            .joinedAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(organizationMemberService.transferOwnership(eq(orgId), eq(callerId), eq(userId)))
            .willReturn(List.of(response));

        mockMvc.perform(post("/organizations/{organizationId}/members/transfer-ownership/{userId}", orgId, userId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].role").value("OWNER"));
    }
}
