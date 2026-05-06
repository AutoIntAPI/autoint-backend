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
        UUID ownerId = userRepository.findByUsername("owner").orElseThrow().getId();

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
}