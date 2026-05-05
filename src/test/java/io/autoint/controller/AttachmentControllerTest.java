package io.autoint.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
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

import io.autoint.enums.AttachmentServiceOwner;
import io.autoint.model.entity.Attachment;
import io.autoint.repository.AttachmentRepository;
import io.autoint.service.GitHubApiClient;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AttachmentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AttachmentRepository attachmentRepository;

    // Stub out GitHub so context loads cleanly — same pattern as AuthControllerTest
    @MockBean
    private GitHubApiClient gitHubApiClient;

    // ----------------------------
    // Helpers
    // ----------------------------

    /**
     * Seeds a real Attachment row in H2 and returns it.
     * The securityToken is set to a known value so tests can pass it as ?token=
     */
    private Attachment seedAttachment(String filename, String mimeType, byte[] data) {
        String knownToken = "test-token-" + UUID.randomUUID();
        return attachmentRepository.save(Attachment.builder()
                .filename(filename)
                .mimeType(mimeType)
                .serviceOwner(AttachmentServiceOwner.USER_AVATAR) // use any valid enum value
                .ownerId(UUID.randomUUID())
                .securityToken(knownToken)
                .data(data)
                .createdAt(Instant.now())
                .build());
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
    // A1: Image — served inline
    // ----------------------------

    @Test
    void downloadAttachment_imageMimeType_returns200WithInlineDisposition() throws Exception {
        byte[] data = "fake-png-bytes".getBytes(StandardCharsets.UTF_8);
        Attachment attachment = seedAttachment("avatar.png", "image/png", data);

        mockMvc.perform(get("/api/attachments/{id}", attachment.getId())
                .param("token", attachment.getSecurityToken()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("Content-Disposition", containsString("inline")))
                .andExpect(content().bytes(data));
    }

    // ----------------------------
    // A2: PDF — served inline
    // ----------------------------

    @Test
    void downloadAttachment_pdfMimeType_returns200WithInlineDisposition() throws Exception {
        byte[] data = "fake-pdf-bytes".getBytes(StandardCharsets.UTF_8);
        Attachment attachment = seedAttachment("report.pdf", "application/pdf", data);

        mockMvc.perform(get("/api/attachments/{id}", attachment.getId())
                .param("token", attachment.getSecurityToken()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", containsString("inline")))
                .andExpect(content().bytes(data));
    }

    // ----------------------------
    // A3: Binary — served as attachment with filename
    // ----------------------------

    @Test
    void downloadAttachment_binaryMimeType_returns200WithAttachmentDisposition() throws Exception {
        byte[] data = "fake-binary".getBytes(StandardCharsets.UTF_8);
        Attachment attachment = seedAttachment("file.bin", "application/octet-stream", data);

        mockMvc.perform(get("/api/attachments/{id}", attachment.getId())
                .param("token", attachment.getSecurityToken()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", containsString("file.bin")))
                .andExpect(content().bytes(data));
    }

    // ----------------------------
    // A4: Wrong token — 403
    // ----------------------------

    @Test
    void downloadAttachment_wrongToken_returns403() throws Exception {
        Attachment attachment = seedAttachment("secret.png", "image/png",
                "data".getBytes(StandardCharsets.UTF_8));

        var actions = mockMvc.perform(get("/api/attachments/{id}", attachment.getId())
                .param("token", "wrong-token"));

        assertErrorEnvelope(actions, HttpStatus.FORBIDDEN, "/api/attachments/" + attachment.getId());
    }

    // ----------------------------
    // A5: Non-existent ID — 404
    // ----------------------------

    @Test
    void downloadAttachment_notFound_returns404() throws Exception {
        UUID nonExistentId = UUID.randomUUID();

        var actions = mockMvc.perform(get("/api/attachments/{id}", nonExistentId)
                .param("token", "any-token"));

        assertErrorEnvelope(actions, HttpStatus.NOT_FOUND, "/api/attachments/" + nonExistentId)
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.message", containsString("not found")));
    }

    // ----------------------------
    // A6: Missing token param — 400
    // ----------------------------

    @Test
    void downloadAttachment_missingToken_returns400() throws Exception {
        UUID anyId = UUID.randomUUID();

        // No ?token= param — Spring should reject with 400 before hitting service
        mockMvc.perform(get("/api/attachments/{id}", anyId))
                .andExpect(status().isBadRequest());
    }
}