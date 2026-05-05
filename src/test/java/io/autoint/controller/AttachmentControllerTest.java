package io.autoint.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.exception.NotFoundException;
import io.autoint.model.dto.response.AttachmentDownloadResult;

class AttachmentControllerTest extends ControllerTestBase {

    @Test
    void downloadAttachment_inlineContent_returns200() throws Exception {
        UUID attachmentId = UUID.randomUUID();
        byte[] data = "data".getBytes(StandardCharsets.UTF_8);
        AttachmentDownloadResult result = new AttachmentDownloadResult(data, "image/png", "avatar.png");

        given(attachmentService.download(eq(attachmentId), eq("token"))).willReturn(result);

        mockMvc.perform(get("/api/attachments/{id}", attachmentId)
                .param("token", "token"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "image/png"))
            .andExpect(header().string("Content-Disposition", containsString("inline")))
            .andExpect(content().bytes(data));
    }

    @Test
    void downloadAttachment_attachmentContent_setsDisposition() throws Exception {
        UUID attachmentId = UUID.randomUUID();
        byte[] data = "data".getBytes(StandardCharsets.UTF_8);
        AttachmentDownloadResult result = new AttachmentDownloadResult(data, "application/octet-stream", "file.bin");

        given(attachmentService.download(eq(attachmentId), eq("token"))).willReturn(result);

        mockMvc.perform(get("/api/attachments/{id}", attachmentId)
                .param("token", "token"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Disposition", containsString("attachment")))
            .andExpect(header().string("Content-Disposition", containsString("file.bin")))
            .andExpect(content().bytes(data));
    }

    @Test
    void downloadAttachment_notFound_returns404() throws Exception {
        UUID attachmentId = UUID.randomUUID();

        willThrow(new NotFoundException("Attachment not found"))
            .given(attachmentService)
            .download(eq(attachmentId), eq("token"));

        var actions = mockMvc.perform(get("/api/attachments/{id}", attachmentId)
                .param("token", "token"));

        assertErrorEnvelope(actions, HttpStatus.NOT_FOUND, "/api/attachments/" + attachmentId)
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                .jsonPath("$.message", containsString("Attachment not found")));
    }
}
