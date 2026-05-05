package io.autoint.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.model.entity.User;
import io.autoint.repository.UserRepository;
import io.autoint.service.GitHubApiClient;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AvatarControllerTest {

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

        mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/auth/register")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(username, password))))
                .andExpect(status().isOk());

        User user = userRepository.findByUsername(username).orElseThrow();
        user.setEmail(username + "@test.com");
        if (user.getRoles() != null) {
            user.setRoles(new HashSet<>(user.getRoles()));
        }
        userRepository.saveAndFlush(user);

        String response = mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/auth/login")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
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
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.status").value(status.value()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.error").value(status.getReasonPhrase()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.message").exists())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.path").value(path))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.timestamp").exists());
    }

    // ----------------------------
    // POST /users/me/avatar
    // ----------------------------

    @Test
    void uploadAvatar_unauthenticated_returns403() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "avatar.png", "image/png", "fake-image".getBytes());

        mockMvc.perform(multipart("/users/me/avatar").file(file))
                .andExpect(status().isForbidden());
    }

    @Test
    void uploadAvatar_validPngFile_returns200WithAvatarUrl() throws Exception {
        String token = registerAndLogin("tester", "password");

        MockMultipartFile file = new MockMultipartFile(
                "file", "avatar.png", "image/png", "fake-png-bytes".getBytes());

        mockMvc.perform(multipart("/users/me/avatar")
                .file(file)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").exists());
    }

    @Test
    void uploadAvatar_missingFile_returns400() throws Exception {
        String token = registerAndLogin("tester", "password");

        // No file part at all — Spring should reject before hitting service
        mockMvc.perform(multipart("/users/me/avatar")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uploadAvatar_replaceExisting_returns200WithNewUrl() throws Exception {
        String token = registerAndLogin("tester", "password");

        MockMultipartFile first = new MockMultipartFile(
                "file", "avatar1.png", "image/png", "first-image".getBytes());
        MockMultipartFile second = new MockMultipartFile(
                "file", "avatar2.png", "image/png", "second-image".getBytes());

        // Upload first avatar
        mockMvc.perform(multipart("/users/me/avatar")
                .file(first)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Replace with second — should still return 200 with a valid url
        mockMvc.perform(multipart("/users/me/avatar")
                .file(second)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").exists());
    }

    // ----------------------------
    // DELETE /users/me/avatar
    // ----------------------------

    @Test
    void deleteAvatar_unauthenticated_returns403() throws Exception {
        mockMvc.perform(delete("/users/me/avatar"))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteAvatar_afterUpload_returns204() throws Exception {
        String token = registerAndLogin("tester", "password");

        // Upload first so there is something to delete
        MockMultipartFile file = new MockMultipartFile(
                "file", "avatar.png", "image/png", "fake-png-bytes".getBytes());

        mockMvc.perform(multipart("/users/me/avatar")
                .file(file)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Now delete
        mockMvc.perform(delete("/users/me/avatar")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteAvatar_noAvatarExists_returns404() throws Exception {
        // User exists but never uploaded an avatar
        String token = registerAndLogin("tester", "password");

        var actions = mockMvc.perform(delete("/users/me/avatar")
                .header("Authorization", "Bearer " + token));

        assertErrorEnvelope(actions, HttpStatus.NOT_FOUND, "/users/me/avatar");
    }

    // ----------------------------
    // GET /users/avatar/image
    // ----------------------------

    @Test
    void getAvatarImage_unauthenticated_returns403() throws Exception {
        mockMvc.perform(get("/users/avatar/image"))
                .andExpect(status().isForbidden());
    }

    @Test
    void getAvatarImage_afterUpload_returns200WithImageBytes() throws Exception {
        String token = registerAndLogin("tester", "password");
        byte[] imageBytes = "fake-png-bytes".getBytes();

        MockMultipartFile file = new MockMultipartFile(
                "file", "avatar.png", "image/png", imageBytes);

        mockMvc.perform(multipart("/users/me/avatar")
                .file(file)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/users/avatar/image")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("image/png")))
                .andExpect(content().bytes(imageBytes));
    }

    @Test
    void getAvatarImage_noAvatarExists_returns404() throws Exception {
        // User exists but never uploaded an avatar
        String token = registerAndLogin("tester", "password");

        var actions = mockMvc.perform(get("/users/avatar/image")
                .header("Authorization", "Bearer " + token));

        assertErrorEnvelope(actions, HttpStatus.NOT_FOUND, "/users/avatar/image");
    }

    @Test
    void getAvatarImage_afterDelete_returns404() throws Exception {
        String token = registerAndLogin("tester", "password");

        MockMultipartFile file = new MockMultipartFile(
                "file", "avatar.png", "image/png", "fake-png-bytes".getBytes());

        // Upload then delete
        mockMvc.perform(multipart("/users/me/avatar")
                .file(file)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/users/me/avatar")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        // Now get should return 404
        var actions = mockMvc.perform(get("/users/avatar/image")
                .header("Authorization", "Bearer " + token));

        assertErrorEnvelope(actions, HttpStatus.NOT_FOUND, "/users/avatar/image");
    }
}