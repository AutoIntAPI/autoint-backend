package io.autoint.controller;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.model.dto.response.AttachmentDownloadResult;
import io.autoint.model.dto.response.AvatarUploadResponse;

class AvatarControllerTest extends ControllerTestBase {

    @Test
    void uploadAvatar_unauthenticated_returns403() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", "data".getBytes());

        mockMvc.perform(multipart("/users/me/avatar")
                .file(file))
            .andExpect(status().isForbidden());
    }

    @Test
    void uploadAvatar_validRequest_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", "data".getBytes());

        given(avatarService.uploadAvatar(eq(userId), any())).willReturn(AvatarUploadResponse.builder()
            .avatarUrl("https://cdn.example.com/avatar.png")
            .build());

        mockMvc.perform(multipart("/users/me/avatar")
                .file(file)
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.avatarUrl").value("https://cdn.example.com/avatar.png"));
    }

    @Test
    void deleteAvatar_validRequest_returns204() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");

        mockMvc.perform(delete("/users/me/avatar")
                .with(bearerToken(token)))
            .andExpect(status().isNoContent());
    }

    @Test
    void getAvatarImage_validRequest_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = givenAuthenticatedUser(userId, "member");
        byte[] data = "image".getBytes(StandardCharsets.UTF_8);

        given(avatarService.getAvatarDownloadResult(eq(userId)))
            .willReturn(new AttachmentDownloadResult(data, "image/png", "avatar.png"));

        mockMvc.perform(get("/users/avatar/image")
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", containsString("image/png")))
            .andExpect(content().bytes(data));
    }
}
