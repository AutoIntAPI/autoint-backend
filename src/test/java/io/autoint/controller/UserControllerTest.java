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
        // Arrange
        String token = registerAndLogin("tester", "password");
        UUID userId = userRepository.findByUsername("tester").orElseThrow().getId();

        // Act + Assert
        mockMvc.perform(get("/users/me")
                .with(bearerToken(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()))
                .andExpect(jsonPath("$.email").value("tester@test.com"));
    }

    @Test
    void getCurrentUser_unauthenticated_returns403() throws Exception {
        // No token — security filter should reject
        mockMvc.perform(get("/users/me"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateCurrentUser_validRequest_returns200() throws Exception {
        // Arrange
        String token = registerAndLogin("tester", "password");

        UpdateCurrentUserRequest request = UpdateCurrentUserRequest.builder()
                .firstName("Ada")
                .lastName("Lovelace")
                .email("ada@example.com")
                .build();

        // Act + Assert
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
        // Arrange
        String token = registerAndLogin("tester", "password");

        UpdateCurrentUserRequest request = UpdateCurrentUserRequest.builder()
                .email("not-an-email") // violates @Email constraint
                .build();

        // Act
        var actions = mockMvc.perform(patch("/users/me")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        // Assert — real validation runs through the service layer
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/users/me")
                .andExpect(jsonPath("$.message", containsString("email")));
    }

    @Test
    void updateUserPreferences_validRequest_returns200() throws Exception {
        // Arrange
        String token = registerAndLogin("tester", "password");

        UpdateUserPreferencesRequest request = UpdateUserPreferencesRequest.builder()
                .theme(Theme.DARK)
                .emailNotifications(true)
                .breakingChangeAlerts(true)
                .weeklyDigest(false)
                .build();

        // Act + Assert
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
        // Arrange
        String token = registerAndLogin("tester", "password");

        SelfDeactivateRequest request = SelfDeactivateRequest.builder()
                .confirmPassword(" ") // blank — @NotBlank should fire
                .build();

        // Act
        var actions = mockMvc.perform(post("/users/me/deactivate")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        // Assert
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/users/me/deactivate")
                .andExpect(jsonPath("$.message", containsString("confirmPassword")));
    }

    @Test
    void selfDeactivate_validRequest_returns200() throws Exception {
        // Arrange — confirmPassword must match what the user registered with
        String token = registerAndLogin("tester", "password");

        SelfDeactivateRequest request = SelfDeactivateRequest.builder()
                .confirmPassword("password") // ← was "secret" before, which caused 400
                .build();

        // Act + Assert
        mockMvc.perform(post("/users/me/deactivate")
                .with(bearerToken(token))
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Your account has been deactivated."));
    }

    @Test
    void getUserById_forbidden_returns403() throws Exception {
        // Arrange — register both users BEFORE making requests
        String callerToken = registerAndLogin("caller", "password");
        registerAndLogin("target", "password"); // must exist before lookup

        UUID targetId = userRepository.findByUsername("target").orElseThrow().getId();

        // Act — caller tries to access another user's profile
        var actions = mockMvc.perform(get("/users/{userId}", targetId)
                .with(bearerToken(callerToken)));

        // Assert — service should reject cross-user access
        assertErrorEnvelope(actions, HttpStatus.FORBIDDEN, "/users/" + targetId)
                .andExpect(jsonPath("$.message", containsString("not allowed")));
    }
}