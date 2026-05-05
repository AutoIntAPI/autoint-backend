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
import io.autoint.enums.Theme;
import io.autoint.model.dto.request.SelfDeactivateRequest;
import io.autoint.model.dto.request.UpdateCurrentUserRequest;
import io.autoint.model.dto.request.UpdateUserPreferencesRequest;

class UserControllerTest extends ControllerTestBase {

    @Test
    void getCurrentUser_authenticated_returns200() throws Exception {
        String token = registerAndLogin("tester", "password");
        UUID userId = userRepository.findByUsername("tester").orElseThrow().getId();

        mockMvc.perform(get("/users/me")
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(userId.toString()))
            .andExpect(jsonPath("$.email").value("tester@test.com"));
    }

    @Test
    void getCurrentUser_unauthenticated_returns403() throws Exception {
        mockMvc.perform(get("/users/me"))
            .andExpect(status().isForbidden());
    }

    @Test
    void updateCurrentUser_validRequest_returns200() throws Exception {
        String token = registerAndLogin("tester", "password");
        UpdateCurrentUserRequest request = UpdateCurrentUserRequest.builder()
            .firstName("Ada")
            .lastName("Lovelace")
            .email("ada@example.com")
            .build();

        mockMvc.perform(patch("/users/me")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.firstName").value("Ada"))
            .andExpect(jsonPath("$.email").value("ada@example.com"));
    }

    @Test
    void updateCurrentUser_invalidEmail_returns400() throws Exception {
        String token = registerAndLogin("tester", "password");
        UpdateCurrentUserRequest request = UpdateCurrentUserRequest.builder()
            .email("not-an-email")
            .build();

        var actions = mockMvc.perform(patch("/users/me")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/users/me")
            .andExpect(jsonPath("$.message", containsString("email")));
    }

    @Test
    void updateUserPreferences_validRequest_returns200() throws Exception {
        String token = registerAndLogin("tester", "password");
        UpdateUserPreferencesRequest request = UpdateUserPreferencesRequest.builder()
            .theme(Theme.DARK)
            .emailNotifications(true)
            .breakingChangeAlerts(true)
            .weeklyDigest(false)
            .build();

        mockMvc.perform(patch("/users/me/preferences")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.theme").value("DARK"))
            .andExpect(jsonPath("$.breakingChangeAlerts").value(true));
    }

    @Test
    void selfDeactivate_blankPassword_returns400() throws Exception {
        String token = registerAndLogin("tester", "password");
        SelfDeactivateRequest request = SelfDeactivateRequest.builder()
            .confirmPassword(" ")
            .build();

        var actions = mockMvc.perform(post("/users/me/deactivate")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/users/me/deactivate")
            .andExpect(jsonPath("$.message", containsString("confirmPassword")));
    }

    @Test
    void selfDeactivate_validRequest_returns200() throws Exception {
        String token = registerAndLogin("tester", "password");
        SelfDeactivateRequest request = SelfDeactivateRequest.builder()
            .confirmPassword("secret")
            .build();

        mockMvc.perform(post("/users/me/deactivate")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Your account has been deactivated."));
    }

    @Test
    void getUserById_forbidden_returns403() throws Exception {
        String token = registerAndLogin("caller", "password");
        UUID targetId = userRepository.findByUsername("target")
            .orElseGet(() -> userRepository.findByUsername("caller").orElseThrow())
            .getId();

        registerAndLogin("target", "password");
        targetId = userRepository.findByUsername("target").orElseThrow().getId();

        var actions = mockMvc.perform(get("/users/{userId}", targetId)
                .with(bearerToken(token)));

        assertErrorEnvelope(actions, HttpStatus.FORBIDDEN, "/users/" + targetId)
            .andExpect(jsonPath("$.message", containsString("not allowed")));
    }
}
