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
import org.springframework.test.web.servlet.MvcResult;

import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectRole;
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
                .with(bearerToken(outsiderToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(CreateProjectRequest.builder().name("Forbidden Project").build())))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/organizations/{organizationId}/members", orgId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddOrUpdateOrganizationMemberRequest.builder()
                    .username("member")
                    .role(OrganizationMemberRole.MEMBER)
                    .build())))
            .andExpect(status().isCreated());

        UUID projectId = createProject(ownerToken, orgId, "Core Platform");

        mockMvc.perform(get("/projects/{projectId}", projectId)
                .with(bearerToken(memberToken)))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(AddProjectMemberRequest.builder()
                    .email("member@test.com")
                    .role(ProjectRole.CONTRIBUTOR)
                    .build())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.projectRole").value("CONTRIBUTOR"));

        mockMvc.perform(get("/projects/{projectId}", projectId)
                .with(bearerToken(memberToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(projectId.toString()));

        mockMvc.perform(patch("/projects/{projectId}/members/{userId}", projectId,
                userRepository.findByUsername("member").orElseThrow().getId())
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(UpdateProjectMemberRoleRequest.builder().role(ProjectRole.VIEWER).build())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.projectRole").value("VIEWER"));

        assertThat(projectMemberRepository.findByProject_IdAndUser_Id(
                projectId,
                userRepository.findByUsername("member").orElseThrow().getId()).orElseThrow().getProjectRole())
            .isEqualTo(ProjectRole.VIEWER);

        mockMvc.perform(delete("/projects/{projectId}/members/{userId}", projectId,
                userRepository.findByUsername("member").orElseThrow().getId())
                .with(bearerToken(ownerToken)))
            .andExpect(status().isNoContent());

        mockMvc.perform(get("/projects/{projectId}", projectId)
                .with(bearerToken(memberToken)))
            .andExpect(status().isForbidden());

        UUID repoId = createAndAttachRepo(ownerToken, projectId);

        mockMvc.perform(post("/projects/{projectId}/delete", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(DeleteProjectRequest.builder().confirmProjectName("Core Platform").build())))
            .andExpect(status().isNoContent());

        assertThat(projectRepository.findById(projectId)).isEmpty();
        assertThat(repoRepository.findById(repoId)).isPresent();
        assertThat(projectMemberRepository.findByProject_Id(projectId)).isEmpty();
    }

    private UUID createAndAttachRepo(String ownerToken, UUID projectId) throws Exception {
        ConnectRepoRequest repoRequest = ConnectRepoRequest.builder()
            .provider(io.autoint.enums.RepoProvider.GITHUB)
            .repositoryUrl("https://github.com/acme/core-platform")
            .accessToken("test-token")
            .webhookSecret("webhook-secret")
            .autoAnalyze(false)
            .build();

        MvcResult result = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                .with(bearerToken(ownerToken))
                .contentType(APPLICATION_JSON)
                .content(toJson(repoRequest)))
            .andExpect(status().isCreated())
            .andReturn();

        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString())
            .get("repositoryId").asText());
    }
}