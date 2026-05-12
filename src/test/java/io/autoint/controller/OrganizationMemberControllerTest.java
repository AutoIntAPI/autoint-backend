package io.autoint.controller;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.enums.OrganizationMemberRole;
import io.autoint.model.dto.request.AddOrUpdateOrganizationMemberRequest;

class OrganizationMemberControllerTest extends ControllerTestBase {

    // Helper: seed a second user as an org MEMBER via repository directly
    private UUID seedMemberUser(String username, UUID orgId, OrganizationMemberRole role) throws Exception {
        registerAndLogin(username, "password");
        io.autoint.model.entity.User user = userRepository.findByEmail(username + "@test.com").orElseThrow();
        organizationMemberRepository.save(
            io.autoint.model.entity.OrganizationMember.builder()
                .organization(organizationRepository.findById(orgId).orElseThrow())
                .user(user)
                .role(role)
                .build()
        );
        return user.getId();
    }

    // ─── List Members ────────────────────────────────────────────────────────────

    @Test
    void listMembers_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/organizations/{organizationId}/members", UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void listMembers_ownerCanList_returns200() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Test Org");

        mockMvc.perform(get("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].role").value("OWNER"));
    }

    @Test
    void listMembers_nonMember_returns403() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Test Org");

        String outsiderToken = registerAndLogin("outsider", "password");

        var actions = mockMvc.perform(get("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(outsiderToken)));

        assertErrorEnvelope(actions, HttpStatus.FORBIDDEN, "/organizations/" + orgId + "/members");
    }

    // ─── Add Member ──────────────────────────────────────────────────────────────

    @Test
    void addMember_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/organizations/{organizationId}/members", UUID.randomUUID())
                .contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("x@example.com")
                    .role(OrganizationMemberRole.MEMBER)
                    .build())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void addMember_missingIdentifier_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Test Org");

        // Neither email nor username provided
        var actions = mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .role(OrganizationMemberRole.MEMBER)
                    .build())));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/organizations/" + orgId + "/members")
            .andExpect(jsonPath("$.message", containsString("email must not be blank")));
    }

    @Test
    void addMember_ownerRoleAssignment_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Test Org");

        var actions = mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("user@example.com")
                    .role(OrganizationMemberRole.OWNER)
                    .build())));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/organizations/" + orgId + "/members")
            .andExpect(jsonPath("$.message", containsString("OWNER role cannot be assigned manually")));
    }

    @Test
    void addMember_validRequest_returns201() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Test Org");

        // registerAndLogin sets email = newmember@test.com — use that same email below
        registerAndLogin("newmember", "password");

        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("newmember@test.com")
                    .role(OrganizationMemberRole.MEMBER)
                    .build())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.role").value("MEMBER"));
    }

    // ─── Update Member Role ──────────────────────────────────────────────────────

    @Test
    void updateMemberRole_ownerRoleAssignment_returns400() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Test Org");
        UUID memberId = seedMemberUser("member", orgId, OrganizationMemberRole.MEMBER);

        var actions = mockMvc.perform(patch("/organizations/{organizationId}/members/{userId}", orgId, memberId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("member@test.com")
                    .role(OrganizationMemberRole.OWNER)
                    .build())));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST,
            "/organizations/" + orgId + "/members/" + memberId)
            .andExpect(jsonPath("$.message", containsString("OWNER role cannot be assigned manually")));
    }

    @Test
    void updateMemberRole_validRequest_returns200() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Test Org");
        UUID memberId = seedMemberUser("member", orgId, OrganizationMemberRole.MEMBER);

        mockMvc.perform(patch("/organizations/{organizationId}/members/{userId}", orgId, memberId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("member@test.com")
                    .role(OrganizationMemberRole.ADMIN)
                    .build())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    // ─── Remove Member ───────────────────────────────────────────────────────────

    @Test
    void removeMember_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(delete("/organizations/{organizationId}/members/{userId}",
                UUID.randomUUID(), UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void removeMember_ownerCanRemoveMember_returns204() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Test Org");
        UUID memberId = seedMemberUser("member", orgId, OrganizationMemberRole.MEMBER);

        mockMvc.perform(delete("/organizations/{organizationId}/members/{userId}", orgId, memberId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isNoContent());
    }

    // ─── Transfer Ownership ──────────────────────────────────────────────────────

    @Test
    void transferOwnership_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/organizations/{organizationId}/members/transfer-ownership/{userId}",
                UUID.randomUUID(), UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void transferOwnership_ownerToAdmin_returns200WithUpdatedRoles() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Test Org");
        UUID newOwnerId = seedMemberUser("newowner", orgId, OrganizationMemberRole.ADMIN);

        mockMvc.perform(post("/organizations/{organizationId}/members/transfer-ownership/{userId}",
                orgId, newOwnerId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isOk())
            // Response is the list of updated members
            .andExpect(jsonPath("$").isArray());
    }
}
