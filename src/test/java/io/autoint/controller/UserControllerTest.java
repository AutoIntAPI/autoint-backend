package io.autoint.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.autoint.enums.Theme;
import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.model.dto.request.SelfDeactivateRequest;
import io.autoint.model.dto.request.UpdateCurrentUserRequest;
import io.autoint.model.dto.request.UpdateUserPreferencesRequest;
import io.autoint.model.entity.User;
import io.autoint.repository.UserRepository;
import io.autoint.service.GitHubApiClient;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class UserControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private ObjectMapper objectMapper;

        @Autowired
        private UserRepository userRepository;

        @MockBean
        private GitHubApiClient gitHubApiClient;

        // ----------------------------
        // Helpers
        // ----------------------------

        private void stubExternalClients() {
                given(gitHubApiClient.listOpenPullRequests(anyString(), anyString())).willReturn(List.of());
                doNothing().when(gitHubApiClient)
                                .installWebhook(anyString(), anyString(), anyString(), anyString());
        }

        private String registerAndLogin(String username, String password) throws Exception {
                stubExternalClients();

                mockMvc.perform(post("/api/auth/register")
                                .contentType(APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new RegisterRequest(username, password))))
                                .andExpect(status().isOk());

                User user = userRepository.findByUsername(username).orElseThrow();
                user.setEmail(username + "@test.com");
                if (user.getRoles() != null) {
                        user.setRoles(new HashSet<>(user.getRoles()));
                }
                userRepository.saveAndFlush(user);

                String response = mockMvc.perform(post("/api/auth/login")
                                .contentType(APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new LoginRequest(username, password))))
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                return objectMapper.readTree(response).get("accessToken").asText();
        }

        private ResultActions assertErrorEnvelope(ResultActions actions,
                        HttpStatus status,
                        String path) throws Exception {
                return actions
                                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                                                .status().is(status.value()))
                                .andExpect(jsonPath("$.status").value(status.value()))
                                .andExpect(jsonPath("$.error").value(status.getReasonPhrase()))
                                .andExpect(jsonPath("$.message").exists())
                                .andExpect(jsonPath("$.path").value(path))
                                .andExpect(jsonPath("$.timestamp").exists());
        }

        // ----------------------------
        // GET /users/me
        // ----------------------------

        @Test
        void getCurrentUser_authenticated_returns200() throws Exception {
                String token = registerAndLogin("tester", "password");
                UUID userId = userRepository.findByUsername("tester").orElseThrow().getId();

                mockMvc.perform(get("/users/me")
                                .header("Authorization", "Bearer " + token))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").value(userId.toString()))
                                .andExpect(jsonPath("$.email").value("tester@test.com"));
        }

        @Test
        void getCurrentUser_unauthenticated_returns403() throws Exception {
                mockMvc.perform(get("/users/me"))
                                .andExpect(status().isForbidden());
        }

        // ----------------------------
        // PATCH /users/me
        // ----------------------------

        @Test
        void updateCurrentUser_validRequest_returns200() throws Exception {
                String token = registerAndLogin("tester", "password");

                UpdateCurrentUserRequest request = UpdateCurrentUserRequest.builder()
                                .firstName("Ada")
                                .lastName("Lovelace")
                                .email("ada@example.com")
                                .build();

                mockMvc.perform(patch("/users/me")
                                .header("Authorization", "Bearer " + token)
                                .contentType(APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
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
                                .header("Authorization", "Bearer " + token)
                                .contentType(APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)));

                assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/users/me")
                                .andExpect(jsonPath("$.message", containsString("email")));
        }

        // ----------------------------
        // PATCH /users/me/preferences
        // ----------------------------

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
                                .header("Authorization", "Bearer " + token)
                                .contentType(APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.theme").value("DARK"))
                                .andExpect(jsonPath("$.breakingChangeAlerts").value(true));
        }

        // ----------------------------
        // POST /users/me/deactivate
        // ----------------------------

        @Test
        void selfDeactivate_blankPassword_returns400() throws Exception {
                String token = registerAndLogin("tester", "password");

                SelfDeactivateRequest request = SelfDeactivateRequest.builder()
                                .confirmPassword(" ")
                                .build();

                var actions = mockMvc.perform(post("/users/me/deactivate")
                                .header("Authorization", "Bearer " + token)
                                .contentType(APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)));

                assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/users/me/deactivate")
                                .andExpect(jsonPath("$.message", containsString("confirmPassword")));
        }

        @Test
        void selfDeactivate_validRequest_returns200() throws Exception {
                String token = registerAndLogin("tester", "password");

                SelfDeactivateRequest request = SelfDeactivateRequest.builder()
                                .confirmPassword("password")
                                .build();

                mockMvc.perform(post("/users/me/deactivate")
                                .header("Authorization", "Bearer " + token)
                                .contentType(APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.message").value("Your account has been deactivated."));
        }

        // ----------------------------
        // GET /users/{userId}
        // ----------------------------

        @Test
        void getUserById_forbidden_returns403() throws Exception {
                String callerToken = registerAndLogin("caller", "password");
                registerAndLogin("target", "password");

                UUID targetId = userRepository.findByUsername("target").orElseThrow().getId();

                var actions = mockMvc.perform(get("/users/{userId}", targetId)
                                .header("Authorization", "Bearer " + callerToken));

                assertErrorEnvelope(actions, HttpStatus.FORBIDDEN, "/users/" + targetId)
                                .andExpect(jsonPath("$.message", containsString("not allowed")));
        }
}