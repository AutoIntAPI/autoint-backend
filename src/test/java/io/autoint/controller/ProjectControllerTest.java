package io.autoint.controller;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.model.dto.request.CreateProjectRequest;
import io.autoint.model.dto.request.DeleteProjectRequest;
import io.autoint.model.dto.request.UpdateProjectRequest;

class ProjectControllerTest extends ControllerTestBase {

    @Test
    void listProjects_withParams_returns200() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        createProject(token, orgId, "Project One");

        mockMvc.perform(get("/organizations/{organizationId}/projects", orgId)
                .param("search", "proj")
                .param("active", "true")
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Project One"));
    }

    @Test
    void listProjects_unauthenticated_returnsUnauthorized() throws Exception {
        UUID orgId = UUID.randomUUID();
        mockMvc.perform(get("/organizations/{organizationId}/projects", orgId))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void createProject_validRequest_returns201() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");

        CreateProjectRequest request = CreateProjectRequest.builder()
            .name("Project One")
            .description("Desc")
            .build();

        mockMvc.perform(post("/organizations/{organizationId}/projects", orgId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("Project One"));
    }

    @Test
    void createProject_invalidRequest_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        CreateProjectRequest request = CreateProjectRequest.builder().name("ab").build();

        var actions = mockMvc.perform(post("/organizations/{organizationId}/projects", orgId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/organizations/" + orgId + "/projects")
            .andExpect(jsonPath("$.message", containsString("name")));
    }

    @Test
    void updateProject_invalidRequest_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project One");
        UpdateProjectRequest request = UpdateProjectRequest.builder().name("ab").build();

        var actions = mockMvc.perform(patch("/projects/{projectId}", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId)
            .andExpect(jsonPath("$.message", containsString("name")));
    }

    @Test
    void deleteProject_missingConfirmName_returns400() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org");
        UUID projectId = createProject(token, orgId, "Project One");
        DeleteProjectRequest request = DeleteProjectRequest.builder().confirmProjectName(" ").build();

        var actions = mockMvc.perform(post("/projects/{projectId}/delete", projectId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/projects/" + projectId + "/delete")
            .andExpect(jsonPath("$.message", containsString("confirmProjectName")));
    }

    @Test
    void getProjectById_forbidden_returns403() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org");
        UUID projectId = createProject(ownerToken, orgId, "Project One");

        String token = registerAndLogin("outsider", "password");

        var actions = mockMvc.perform(get("/projects/{projectId}", projectId)
                .with(bearerToken(token)));

        assertErrorEnvelope(actions, HttpStatus.FORBIDDEN, "/projects/" + projectId)
            .andExpect(jsonPath("$.message", containsString("not a member")));
    }
}
