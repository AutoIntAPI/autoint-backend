package io.autoint.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.autoint.enums.AttachmentServiceOwner;
import io.autoint.integration.support.IntegrationTestBase;
import io.autoint.model.dto.request.AttachmentUploadRequest;

class AttachmentLifecycleIT extends IntegrationTestBase {

    @Test
    void attachmentDownloadAndDeletion_workThroughControllerAndService() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();

        var response = attachmentService.upload(
            new AttachmentUploadRequest("spec.pdf", "application/pdf", AttachmentServiceOwner.ORGANIZATION_ASSET, ownerId),
            "hello attachment".getBytes());

        assertThat(attachmentRepository.findById(response.id())).isPresent();

        String tokenValue = attachmentRepository.findById(response.id()).orElseThrow().getSecurityToken();

        mockMvc.perform(get("/api/attachments/{id}", response.id())
            .param("token", tokenValue))
            .andExpect(status().isOk())
            .andExpect(content().bytes("hello attachment".getBytes()))
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("inline")));

        mockMvc.perform(get("/api/attachments/{id}", response.id())
                .param("token", "wrong-token"))
            .andExpect(status().isForbidden());

        attachmentService.deleteByOwner(ownerId, AttachmentServiceOwner.ORGANIZATION_ASSET);

        assertThat(attachmentRepository.findById(response.id())).isEmpty();
        assertThat(attachmentRepository.findByOwnerIdAndServiceOwner(ownerId, AttachmentServiceOwner.ORGANIZATION_ASSET))
            .isEmpty();
    }

    // ── Negative path tests ───────────────────────────────────────────────────

    @Test
    void download_missingTokenParam_returnsBadRequest() throws Exception {
        registerAndLogin("owner", "password");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();

        var response = attachmentService.upload(
            new AttachmentUploadRequest("spec.pdf", "application/pdf", AttachmentServiceOwner.ORGANIZATION_ASSET, ownerId),
            "hello".getBytes());

        // No token query parameter at all
        mockMvc.perform(get("/api/attachments/{id}", response.id()))
            .andExpect(status().isBadRequest());
    }

    @Test
    void download_unknownId_returnsNotFound() throws Exception {
        registerAndLogin("owner", "password");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();

        var response = attachmentService.upload(
            new AttachmentUploadRequest("spec.pdf", "application/pdf", AttachmentServiceOwner.ORGANIZATION_ASSET, ownerId),
            "hello".getBytes());
        String validToken = attachmentRepository.findById(response.id()).orElseThrow().getSecurityToken();

        mockMvc.perform(get("/api/attachments/{id}", UUID.randomUUID())
                .param("token", validToken))
            .andExpect(status().isNotFound());
    }

    @Test
    void download_afterDeletion_returnsNotFound() throws Exception {
        registerAndLogin("owner", "password");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();

        var response = attachmentService.upload(
            new AttachmentUploadRequest("spec.pdf", "application/pdf", AttachmentServiceOwner.ORGANIZATION_ASSET, ownerId),
            "hello".getBytes());
        String tokenValue = attachmentRepository.findById(response.id()).orElseThrow().getSecurityToken();

        attachmentService.deleteByOwner(ownerId, AttachmentServiceOwner.ORGANIZATION_ASSET);

        mockMvc.perform(get("/api/attachments/{id}", response.id())
                .param("token", tokenValue))
            .andExpect(status().isNotFound());
    }

    @Test
    void deleteByOwner_differentOwner_leavesAttachmentIntact() throws Exception {
        registerAndLogin("owner", "password");
        UUID ownerId = userRepository.findByEmail("owner@test.com").orElseThrow().getId();
        UUID otherId = UUID.randomUUID();

        var response = attachmentService.upload(
            new AttachmentUploadRequest("spec.pdf", "application/pdf", AttachmentServiceOwner.ORGANIZATION_ASSET, ownerId),
            "hello".getBytes());

        // Delete with a different ownerId — should be a no-op, not throw
        attachmentService.deleteByOwner(otherId, AttachmentServiceOwner.ORGANIZATION_ASSET);

        // Original attachment must still exist
        assertThat(attachmentRepository.findById(response.id())).isPresent();
    }
}
