package io.autoint.controller;

import static io.autoint.controller.support.RequestFactory.validCreateOrganizationRequest;
import static io.autoint.controller.support.RequestFactory.validDeleteOrganizationRequest;
import static io.autoint.controller.support.RequestFactory.validUpdateOrganizationRequest;
import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.exception.ForbiddenException;
import io.autoint.model.dto.request.CreateOrganizationRequest;
import io.autoint.model.dto.request.DeleteOrganizationRequest;
import io.autoint.model.dto.request.UpdateOrganizationRequest;
import io.autoint.model.dto.response.OrganizationDetailResponse;
import io.autoint.model.dto.response.OrganizationSummaryResponse;

class OrganizationControllerTest extends ControllerTestBase {

    @Test
    void listMyOrganizations_withSearch_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        OrganizationSummaryResponse summary = OrganizationSummaryResponse.builder()
            .id(UUID.randomUUID())
            .name("Acme")
            .description("Desc")
            .memberCount(3)
            .createdAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(organizationService.listMyOrganizations(eq(userId), any()))
            .willReturn(List.of(summary));

        mockMvc.perform(get("/organizations")
                .param("search", "acme")
                .with(bearerToken(token)))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
            .andExpect(jsonPath("$[0].id").value(summary.getId().toString()))
            .andExpect(jsonPath("$[0].name").value("Acme"));

        ArgumentCaptor<io.autoint.model.dto.request.OrgListParams> captor =
            ArgumentCaptor.forClass(io.autoint.model.dto.request.OrgListParams.class);
        org.mockito.Mockito.verify(organizationService).listMyOrganizations(eq(userId), captor.capture());
        assertThat(captor.getValue().getSearch()).isEqualTo("acme");
    }

    @Test
    void listMyOrganizations_unauthenticated_returns403() throws Exception {
        mockMvc.perform(get("/organizations"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    void createOrganization_validRequest_returns201() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "owner");
        OrganizationDetailResponse detail = OrganizationDetailResponse.builder()
            .id(UUID.randomUUID())
            .name("Acme Org")
            .description("Desc")
            .memberCount(1)
            .projectCount(0)
            .createdBy(userId)
            .createdAt(Instant.parse("2024-01-01T00:00:00Z"))
            .updatedAt(Instant.parse("2024-01-01T00:00:00Z"))
            .build();

        given(organizationService.createOrganization(eq(userId), any(CreateOrganizationRequest.class)))
            .willReturn(detail);

        mockMvc.perform(post("/organizations")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(validCreateOrganizationRequest())))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated())
            .andExpect(jsonPath("$.id").value(detail.getId().toString()))
            .andExpect(jsonPath("$.name").value("Acme Org"));
    }

    @Test
    void createOrganization_invalidRequest_returns400() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "owner");
        CreateOrganizationRequest request = CreateOrganizationRequest.builder().name("ab").build();

        var actions = mockMvc.perform(post("/organizations")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/organizations")
            .andExpect(jsonPath("$.message", containsString("name")));
    }

    @Test
    void updateOrganization_invalidRequest_returns400() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "owner");
        UpdateOrganizationRequest request = UpdateOrganizationRequest.builder().name("ab").build();
        UUID orgId = UUID.randomUUID();

        var actions = mockMvc.perform(patch("/organizations/{organizationId}", orgId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/organizations/" + orgId)
            .andExpect(jsonPath("$.message", containsString("name")));
    }

    @Test
    void deleteOrganization_missingConfirmName_returns400() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "owner");
        UUID orgId = UUID.randomUUID();
        DeleteOrganizationRequest request = DeleteOrganizationRequest.builder().confirmOrganizationName(" ").build();

        var actions = mockMvc.perform(post("/organizations/{organizationId}/delete", orgId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/organizations/" + orgId + "/delete")
            .andExpect(jsonPath("$.message", containsString("confirmOrganizationName")));
    }

    @Test
    void deleteOrganization_forbidden_returns403() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        UUID orgId = UUID.randomUUID();
        DeleteOrganizationRequest request = validDeleteOrganizationRequest();

        willThrow(new ForbiddenException("Only owners can delete"))
            .given(organizationService)
            .deleteOrganization(eq(orgId), eq(userId), any(DeleteOrganizationRequest.class));

        var actions = mockMvc.perform(post("/organizations/{organizationId}/delete", orgId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.FORBIDDEN, "/organizations/" + orgId + "/delete")
            .andExpect(jsonPath("$.message", containsString("Only owners can delete")));
    }

    @Test
    void getOrganization_unauthenticated_returns403() throws Exception {
        UUID orgId = UUID.randomUUID();
        mockMvc.perform(get("/organizations/{organizationId}", orgId))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    void updateOrganization_validRequest_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "owner");
        UUID orgId = UUID.randomUUID();
        OrganizationDetailResponse detail = OrganizationDetailResponse.builder()
            .id(orgId)
            .name("Updated Org")
            .description("Updated")
            .memberCount(2)
            .projectCount(1)
            .createdBy(userId)
            .createdAt(Instant.parse("2024-01-01T00:00:00Z"))
            .updatedAt(Instant.parse("2024-01-02T00:00:00Z"))
            .build();

        given(organizationService.updateOrganization(eq(orgId), eq(userId), any(UpdateOrganizationRequest.class)))
            .willReturn(detail);

        mockMvc.perform(patch("/organizations/{organizationId}", orgId)
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(validUpdateOrganizationRequest())))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
            .andExpect(jsonPath("$.id").value(orgId.toString()))
            .andExpect(jsonPath("$.name").value("Updated Org"));
    }
}
