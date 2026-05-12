package io.autoint.integration;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.autoint.enums.OrganizationMemberRole;
import io.autoint.integration.support.IntegrationTestBase;
import io.autoint.model.dto.request.AddOrUpdateOrganizationMemberRequest;
import io.autoint.model.dto.request.CreateOrganizationRequest;
import io.autoint.model.dto.request.UpdateOrganizationRequest;

class OrgLifecycleIT extends IntegrationTestBase {

    @Test
    void ownerCreatesOrg_updatesOrg_andManagesMemberships() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerUser("member", "password");
        registerUser("guest", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Corp");
        mockMvc.perform(patch("/organizations/{organizationId}", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(UpdateOrganizationRequest.builder().name("Acme Updated").build())))
            .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Acme Updated"));
        org.junit.jupiter.api.Assertions.assertEquals(
            "Acme Updated", organizationRepository.findById(orgId).orElseThrow().getName());
        mockMvc.perform(get("/organizations/{organizationId}", orgId).with(bearerToken(ownerToken)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Acme Updated"));
        String memberToken = loginAndGetTokens("member", "password").getAccessToken();
        mockMvc.perform(get("/organizations/{organizationId}", orgId).with(bearerToken(memberToken)))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("member@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("MEMBER"));
        mockMvc.perform(get("/organizations/{organizationId}", orgId).with(bearerToken(memberToken)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(orgId.toString()));
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(memberToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("guest@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isForbidden());
        UUID memberId = userRepository.findByEmail("member@test.com").orElseThrow().getId();
        mockMvc.perform(patch("/organizations/{organizationId}/members/{userId}", orgId, memberId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("member@test.com").role(OrganizationMemberRole.ADMIN).build())))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(memberToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("guest@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        org.junit.jupiter.api.Assertions.assertTrue(
            organizationMemberRepository.existsByOrganizationIdAndUserId(
                orgId, userRepository.findByEmail("guest@test.com").orElseThrow().getId()));
    }

    // ── Negative path tests ───────────────────────────────────────────────────

    @Test
    void createOrg_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/organizations").contentType(APPLICATION_JSON)
                .content(toJson(CreateOrganizationRequest.builder().name("Sneaky Org").build())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void updateOrg_byNonOwnerMember_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String memberToken = registerAndLogin("member", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Corp");
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("member@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        mockMvc.perform(patch("/organizations/{organizationId}", orgId)
                .with(bearerToken(memberToken)).contentType(APPLICATION_JSON)
                .content(toJson(UpdateOrganizationRequest.builder().name("Hijacked").build())))
            .andExpect(status().isForbidden());
    }

    @Test
    void updateOrg_unknownOrgId_returnsNotFound() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        mockMvc.perform(patch("/organizations/{organizationId}", UUID.randomUUID())
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(UpdateOrganizationRequest.builder().name("Ghost").build())))
            .andExpect(status().isNotFound());
    }

    @Test
    void addMember_userNotFound_returnsNotFound() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Corp");
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("ghost-user@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isNotFound());
    }

    @Test
    void addMember_alreadyMember_returnsConflict() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerUser("member", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Corp");
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("member@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("member@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isConflict());
    }

    @Test
    void updateMember_unknownUser_returnsNotFound() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Corp");
        mockMvc.perform(patch("/organizations/{organizationId}/members/{userId}", orgId, UUID.randomUUID())
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("owner@test.com").role(OrganizationMemberRole.ADMIN).build())))
            .andExpect(status().isNotFound());
    }

    @Test
    void removeMember_byNonOwner_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String memberToken = registerAndLogin("member", "password");
        registerUser("target", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Corp");
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("member@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("target@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        UUID targetId = userRepository.findByEmail("target@test.com").orElseThrow().getId();
        mockMvc.perform(delete("/organizations/{organizationId}/members/{userId}", orgId, targetId)
                .with(bearerToken(memberToken)))
            .andExpect(status().isForbidden());
    }

    @Test
    void getOrg_unknownOrgId_returnsNotFound() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        mockMvc.perform(get("/organizations/{organizationId}", UUID.randomUUID())
                .with(bearerToken(ownerToken)))
            .andExpect(status().isNotFound());
    }

    @Test
    void getOrg_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/organizations/{organizationId}", UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }
}
