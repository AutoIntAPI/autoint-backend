package io.autoint.integration;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.test.web.servlet.MvcResult;

import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.RepoProvider;
import io.autoint.integration.support.IntegrationTestBase;
import io.autoint.model.dto.request.AddOrUpdateOrganizationMemberRequest;
import io.autoint.model.dto.request.AddProjectMemberRequest;
import io.autoint.model.dto.request.ConnectRepoRequest;
import io.autoint.model.dto.request.CreateProjectRequest;
import io.autoint.model.dto.request.DeleteProjectRequest;
import io.autoint.model.dto.request.UpdateProjectMemberRoleRequest;

class ProjectLifecycleIT extends IntegrationTestBase {

    @Test
    void projectLifecycle_withMembershipAndCascadeCleanup_works() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String memberToken = registerAndLogin("member", "password");
        String outsiderToken = registerAndLogin("outsider", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        mockMvc.perform(post("/organizations/{organizationId}/projects", orgId)
                .with(bearerToken(outsiderToken)).contentType(APPLICATION_JSON)
                .content(toJson(CreateProjectRequest.builder().name("Forbidden Project").build())))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("member@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");
        mockMvc.perform(get("/projects/{projectId}", projectId).with(bearerToken(memberToken)))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("member@test.com").role(ProjectRole.CONTRIBUTOR).build())))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.projectRole").value("CONTRIBUTOR"));
        mockMvc.perform(get("/projects/{projectId}", projectId).with(bearerToken(memberToken)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(projectId.toString()));
        mockMvc.perform(patch("/projects/{projectId}/members/{userId}", projectId,
                userRepository.findByEmail("member@test.com").orElseThrow().getId())
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(UpdateProjectMemberRoleRequest.builder().role(ProjectRole.VIEWER).build())))
            .andExpect(status().isOk()).andExpect(jsonPath("$.projectRole").value("VIEWER"));
        assertThat(projectMemberRepository.findByProject_IdAndUser_Id(
                projectId, userRepository.findByEmail("member@test.com").orElseThrow().getId())
            .orElseThrow().getProjectRole()).isEqualTo(ProjectRole.VIEWER);
        mockMvc.perform(delete("/projects/{projectId}/members/{userId}", projectId,
                userRepository.findByEmail("member@test.com").orElseThrow().getId())
                .with(bearerToken(ownerToken)))
            .andExpect(status().isNoContent());
        mockMvc.perform(get("/projects/{projectId}", projectId).with(bearerToken(memberToken)))
            .andExpect(status().isForbidden());
        UUID repoId = createAndAttachRepo(ownerToken, projectId);
        mockMvc.perform(post("/projects/{projectId}/delete", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(DeleteProjectRequest.builder().confirmProjectName("Core Platform").build())))
            .andExpect(status().isNoContent());
        assertThat(projectRepository.findById(projectId)).isEmpty();
        assertThat(repoRepository.findById(repoId)).isEmpty();
        assertThat(projectMemberRepository.findByProject_Id(projectId)).isEmpty();
    }

    // ── Negative path tests ───────────────────────────────────────────────────

    @Test
    void createProject_unauthenticated_returnsUnauthorized() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        mockMvc.perform(post("/organizations/{organizationId}/projects", orgId)
                .contentType(APPLICATION_JSON)
                .content(toJson(CreateProjectRequest.builder().name("Secret").build())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void createProject_blankName_returnsBadRequest() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        var actions = mockMvc.perform(post("/organizations/{organizationId}/projects", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(CreateProjectRequest.builder().name("").build())));
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/organizations/" + orgId + "/projects");
    }

    @Test
    void createProject_unknownOrg_returnsNotFound() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        mockMvc.perform(post("/organizations/{organizationId}/projects", UUID.randomUUID())
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(CreateProjectRequest.builder().name("Ghost").build())))
            .andExpect(status().isNotFound());
    }

    @Test
    void addProjectMember_userNotFound_returnsNotFound() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");
        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("ghost@nowhere.com").role(ProjectRole.CONTRIBUTOR).build())))
            .andExpect(status().isNotFound());
    }

    @Test
    void addProjectMember_duplicate_returnsConflict() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("member", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("member@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");
        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("member@test.com").role(ProjectRole.CONTRIBUTOR).build())))
            .andExpect(status().isCreated());
        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("member@test.com").role(ProjectRole.VIEWER).build())))
            .andExpect(status().isConflict());
    }

    @Test
    void addProjectMember_byContributor_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String contributorToken = registerAndLogin("contributor", "password");
        registerUser("target", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("contributor@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");
        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("contributor@test.com").role(ProjectRole.CONTRIBUTOR).build())))
            .andExpect(status().isCreated());
        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(contributorToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("target@test.com").role(ProjectRole.VIEWER).build())))
            .andExpect(status().isForbidden());
    }

    @Test
    void updateProjectMemberRole_userNotInProject_returnsNotFound() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerUser("stranger", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");
        UUID strangerId = userRepository.findByEmail("stranger@test.com").orElseThrow().getId();
        mockMvc.perform(patch("/projects/{projectId}/members/{userId}", projectId, strangerId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(UpdateProjectMemberRoleRequest.builder().role(ProjectRole.VIEWER).build())))
            .andExpect(status().isNotFound());
    }

    @Test
    void removeProjectMember_byContributor_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String contributorToken = registerAndLogin("contributor", "password");
        registerAndLogin("target", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("contributor@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("target@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");
        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("contributor@test.com").role(ProjectRole.CONTRIBUTOR).build())))
            .andExpect(status().isCreated());
        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("target@test.com").role(ProjectRole.VIEWER).build())))
            .andExpect(status().isCreated());
        UUID targetId = userRepository.findByEmail("target@test.com").orElseThrow().getId();
        mockMvc.perform(delete("/projects/{projectId}/members/{userId}", projectId, targetId)
                .with(bearerToken(contributorToken)))
            .andExpect(status().isForbidden());
    }

    @Test
    void deleteProject_wrongConfirmName_returnsBadRequest() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");
        var actions = mockMvc.perform(post("/projects/{projectId}/delete", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(DeleteProjectRequest.builder().confirmProjectName("Wrong Name").build())));
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/delete");
    }

    @Test
    void deleteProject_byNonOwner_returnsForbidden() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String memberToken = registerAndLogin("member", "password");
        UUID orgId = createOrganization(ownerToken, "Acme Org");
        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .email("member@test.com").role(OrganizationMemberRole.MEMBER).build())))
            .andExpect(status().isCreated());
        UUID projectId = createProject(ownerToken, orgId, "Core Platform");
        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("member@test.com").role(ProjectRole.CONTRIBUTOR).build())))
            .andExpect(status().isCreated());
        mockMvc.perform(post("/projects/{projectId}/delete", projectId)
                .with(bearerToken(memberToken)).contentType(APPLICATION_JSON)
                .content(toJson(DeleteProjectRequest.builder().confirmProjectName("Core Platform").build())))
            .andExpect(status().isForbidden());
    }

    @Test
    void getProject_unknownId_returnsNotFound() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        mockMvc.perform(get("/projects/{projectId}", UUID.randomUUID()).with(bearerToken(ownerToken)))
            .andExpect(status().isNotFound());
    }

    private UUID createAndAttachRepo(String ownerToken, UUID projectId) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(ownerToken)).contentType(APPLICATION_JSON)
                .content(toJson(ConnectRepoRequest.builder()
                    .provider(RepoProvider.GITHUB)
                    .repositoryUrl("https://github.com/acme/core-platform")
                    .accessToken("test-token").webhookSecret("webhook-secret").autoAnalyze(false).build())))
            .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString())
            .get("repositoryId").asText());
    }
}
