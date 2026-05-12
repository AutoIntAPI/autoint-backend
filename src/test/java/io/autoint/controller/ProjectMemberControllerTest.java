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
import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.model.dto.request.AddProjectMemberRequest;
import io.autoint.model.dto.request.UpdateProjectMemberRoleRequest;
import io.autoint.model.entity.ProjectMember;

class ProjectMemberControllerTest extends ControllerTestBase {

    // Helper: register a new user and seed them directly as a project member via the repository.
    // We bypass the HTTP add-member endpoint to avoid email/role constraints in the service.
    private UUID seedProjectMember(UUID projectId, String username, ProjectRole role,
        ProjectMemberStatus memberStatus) throws Exception {

    String token = registerAndLogin(username, "password");
    // registerAndLogin already asserts isOk() on registration, so if we get here it succeeded

    io.autoint.model.entity.User user = userRepository.findByEmail(username + "@test.com")
        .orElseThrow(() -> new IllegalStateException("User not found after registration: " + username));

    io.autoint.model.entity.Project project = projectRepository.findById(projectId)
        .orElseThrow(() -> new IllegalStateException("Project not found: " + projectId));

    projectMemberRepository.saveAndFlush(ProjectMember.builder()  // saveAndFlush, not save
        .project(project)
        .user(user)
        .projectRole(role)
        .status(memberStatus)
        .build());

    return user.getId();
}

    // ─── List Project Members ────────────────────────────────────────────────────

    @Test
    void listProjectMembers_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/projects/{projectId}/members", UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void listProjectMembers_ownerCanList_returns200() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org");
        UUID projectId = createProject(ownerToken, orgId, "Project");

        mockMvc.perform(get("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].projectRole").value("OWNER"));
    }

    @Test
    void listProjectMembers_withRoleFilter_returnsFiltered() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org");
        UUID projectId = createProject(ownerToken, orgId, "Project");
        seedProjectMember(projectId, "contributor", ProjectRole.CONTRIBUTOR, ProjectMemberStatus.ACTIVE);

        mockMvc.perform(get("/projects/{projectId}/members", projectId)
                .param("role", "CONTRIBUTOR")
                .with(bearerToken(ownerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].projectRole").value("CONTRIBUTOR"));
    }

    @Test
    void listProjectMembers_nonMember_returns403() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org");
        UUID projectId = createProject(ownerToken, orgId, "Project");

        String outsiderToken = registerAndLogin("outsider", "password");

        var actions = mockMvc.perform(get("/projects/{projectId}/members", projectId)
                .with(bearerToken(outsiderToken)));

        assertErrorEnvelope(actions, HttpStatus.FORBIDDEN, "/projects/" + projectId + "/members");
    }

    // ─── Add Project Member ──────────────────────────────────────────────────────

    @Test
    void addProjectMember_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/projects/{projectId}/members", UUID.randomUUID())
                .contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("user@example.com")
                    .role(ProjectRole.CONTRIBUTOR)
                    .build())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void addProjectMember_blankEmail_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");

        var actions = mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("   ")
                    .role(ProjectRole.CONTRIBUTOR)
                    .build())));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/members")
            .andExpect(jsonPath("$.message", containsString("email")));
    }

    @Test
    void addProjectMember_ownerRoleAssignment_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project");

        var actions = mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("user@example.com")
                    .role(ProjectRole.OWNER)
                    .build())));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/members")
            .andExpect(jsonPath("$.message", containsString("role")));
    }

    @Test
    void addProjectMember_validRequest_returns201() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org");
        UUID projectId = createProject(ownerToken, orgId, "Project");

        // registerAndLogin sets email = newmember@test.com — use that same email below
        registerAndLogin("newmember", "password");

        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("newmember@test.com")
                    .role(ProjectRole.CONTRIBUTOR)
                    .build())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.projectId").value(projectId.toString()))
            .andExpect(jsonPath("$.projectRole").value("CONTRIBUTOR"));
    }

    // ─── Update Member Role ──────────────────────────────────────────────────────

    @Test
    void updateProjectMemberRole_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(patch("/projects/{projectId}/members/{userId}",
                UUID.randomUUID(), UUID.randomUUID())
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateProjectMemberRoleRequest.builder().role(ProjectRole.ADMIN).build())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void updateProjectMemberRole_ownerRoleAssignment_returns400() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org");
        UUID projectId = createProject(ownerToken, orgId, "Project");
        UUID memberId = seedProjectMember(projectId, "member", ProjectRole.CONTRIBUTOR, ProjectMemberStatus.ACTIVE);

        var actions = mockMvc.perform(patch("/projects/{projectId}/members/{userId}", projectId, memberId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateProjectMemberRoleRequest.builder().role(ProjectRole.OWNER).build())));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST,
            "/projects/" + projectId + "/members/" + memberId)
            .andExpect(jsonPath("$.message", containsString("role")));
    }

    @Test
    void updateProjectMemberRole_validRequest_returns200() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org");
        UUID projectId = createProject(ownerToken, orgId, "Project");
        UUID memberId = seedProjectMember(projectId, "member", ProjectRole.CONTRIBUTOR, ProjectMemberStatus.ACTIVE);

        mockMvc.perform(patch("/projects/{projectId}/members/{userId}", projectId, memberId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateProjectMemberRoleRequest.builder().role(ProjectRole.ADMIN).build())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.projectRole").value("ADMIN"));
    }

    // ─── Remove Project Member ───────────────────────────────────────────────────

    @Test
    void removeProjectMember_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(delete("/projects/{projectId}/members/{userId}",
                UUID.randomUUID(), UUID.randomUUID()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void removeProjectMember_ownerCanRemove_returns204() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org");
        UUID projectId = createProject(ownerToken, orgId, "Project");
        UUID memberId = seedProjectMember(projectId, "member", ProjectRole.CONTRIBUTOR, ProjectMemberStatus.ACTIVE);

        mockMvc.perform(delete("/projects/{projectId}/members/{userId}", projectId, memberId)
                .with(bearerToken(ownerToken)))
            .andExpect(status().isNoContent());
    }
}
