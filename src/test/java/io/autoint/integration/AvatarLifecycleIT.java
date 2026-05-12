package io.autoint.integration;

import static io.autoint.controller.support.SecurityTestUtils.bearerToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.enums.AttachmentServiceOwner;

class AvatarLifecycleIT extends ControllerTestBase {

    @Test
    void uploadDownloadDeleteAndValidation_workForAvatarLifecycle() throws Exception {
        String token = registerAndLogin("avataruser", "password");
        byte[] imageBytes = new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47 };

        mockMvc.perform(multipart("/users/me/avatar")
                .file(new MockMultipartFile("file", "avatar.png", "image/png", imageBytes))
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.avatarUrl").exists());

        assertThat(userRepository.findByEmail("avataruser@test.com").orElseThrow().getAvatarUrl()).isNotBlank();

        mockMvc.perform(get("/users/avatar/image")
                .with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(content().contentType("image/png"));

        mockMvc.perform(delete("/users/me/avatar")
                .with(bearerToken(token)))
            .andExpect(status().isNoContent());

        assertThat(userRepository.findByEmail("avataruser@test.com").orElseThrow().getAvatarUrl()).isNull();
        assertThat(attachmentRepository.findByOwnerIdAndServiceOwner(
            userRepository.findByEmail("avataruser@test.com").orElseThrow().getId(),
            AttachmentServiceOwner.USER_AVATAR)).isEmpty();

        mockMvc.perform(get("/users/avatar/image"))
            .andExpect(status().isUnauthorized());

        byte[] oversized = new byte[5 * 1024 * 1024 + 1];
        mockMvc.perform(multipart("/users/me/avatar")
                .file(new MockMultipartFile("file", "avatar.png", "image/png", oversized))
                .with(bearerToken(token)))
            .andExpect(status().isBadRequest());
    }

    // ── Negative path tests ───────────────────────────────────────────────────

    @Test
    void upload_invalidContentType_returnsBadRequest() throws Exception {
        String token = registerAndLogin("avataruser", "password");

        mockMvc.perform(multipart("/users/me/avatar")
                .file(new MockMultipartFile("file", "document.pdf", "application/pdf",
                    new byte[]{0x25, 0x50, 0x44, 0x46}))
                .with(bearerToken(token)))
            .andExpect(status().isBadRequest());
    }

    @Test
    void upload_emptyFile_returnsBadRequest() throws Exception {
        String token = registerAndLogin("avataruser", "password");

        mockMvc.perform(multipart("/users/me/avatar")
                .file(new MockMultipartFile("file", "empty.png", "image/png", new byte[0]))
                .with(bearerToken(token)))
            .andExpect(status().isBadRequest());
    }

    @Test
    void upload_missingFilePart_returnsBadRequest() throws Exception {
        String token = registerAndLogin("avataruser", "password");

        // Multipart request with no 'file' part
        mockMvc.perform(multipart("/users/me/avatar")
                .with(bearerToken(token)))
            .andExpect(status().isBadRequest());
    }

    @Test
    void download_whenNoAvatarSet_returnsNotFound() throws Exception {
        String token = registerAndLogin("avataruser", "password");
        // User registered but no avatar uploaded yet

        mockMvc.perform(get("/users/avatar/image")
                .with(bearerToken(token)))
            .andExpect(status().isNotFound());
    }

    @Test
    void delete_whenNoAvatarSet_returnsNotFound() throws Exception {
        String token = registerAndLogin("avataruser", "password");

        mockMvc.perform(delete("/users/me/avatar")
                .with(bearerToken(token)))
            .andExpect(status().isNotFound());
    }

    @Test
    void delete_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(delete("/users/me/avatar"))
            .andExpect(status().isUnauthorized());
    }
}
