package io.autoint.integration;

import static org.springframework.http.MediaType.APPLICATION_JSON;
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
import io.autoint.model.dto.request.UpdateOrganizationRequest;

class OrgLifecycleIT extends IntegrationTestBase {

    @Test
    void ownerCreatesOrg_updatesOrg_andManagesMemberships() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerUser("member", "password");
        registerUser("guest", "password");

        UUID orgId = createOrganization(ownerToken, "Acme Corp");

        mockMvc.perform(patch("/organizations/{organizationId}", orgId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateOrganizationRequest.builder().name("Acme Updated").build())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Acme Updated"));

        org.junit.jupiter.api.Assertions.assertEquals(
            "Acme Updated",
            organizationRepository.findById(orgId).orElseThrow().getName());

        mockMvc.perform(get("/organizations/{organizationId}", orgId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Acme Updated"));

        String memberToken = loginAndGetTokens("member", "password").getAccessToken();

        mockMvc.perform(get("/organizations/{organizationId}", orgId)
                .with(bearerToken(memberToken)))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                        .username("member")
                        .role(OrganizationMemberRole.MEMBER)
                        .build())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.role").value("MEMBER"));

        mockMvc.perform(get("/organizations/{organizationId}", orgId)
                .with(bearerToken(memberToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(orgId.toString()));

        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(memberToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                        .username("guest")
                        .role(OrganizationMemberRole.MEMBER)
                        .build())))
            .andExpect(status().isForbidden());

        UUID memberId = userRepository.findByUsername("member").orElseThrow().getId();

        mockMvc.perform(patch("/organizations/{organizationId}/members/{userId}", orgId, memberId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                        .username("member")
                        .role(OrganizationMemberRole.ADMIN)
                        .build())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("ADMIN"));

        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(memberToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                        .username("guest")
                        .role(OrganizationMemberRole.MEMBER)
                        .build())))
            .andExpect(status().isCreated());

        org.junit.jupiter.api.Assertions.assertTrue(
            organizationMemberRepository.existsByOrganizationIdAndUserId(
                orgId,
                userRepository.findByUsername("guest").orElseThrow().getId()));
    }
}