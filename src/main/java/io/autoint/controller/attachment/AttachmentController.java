package io.autoint.controller.attachment;

import java.util.UUID;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.attachment.AttachmentDownloadResult;
import io.autoint.service.attachment.AttachmentService;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/attachments")
public class AttachmentController {

    private final AttachmentService attachmentService;

    @GetMapping("/{id}")
    public ResponseEntity<ByteArrayResource> downloadAttachment(
            @PathVariable UUID id,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        String token = extractAttachmentToken(authorization);
        AttachmentDownloadResult result = attachmentService.download(id, token);

        boolean inline = isInlineContent(result.mimeType());
        ContentDisposition disposition = inline
            ? ContentDisposition.inline().filename(result.filename()).build()
            : ContentDisposition.attachment().filename(result.filename()).build();

        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(result.mimeType()))
            .contentLength(result.length())
            .header(HttpHeaders.CACHE_CONTROL, "private, no-store, max-age=0")
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .body(new ByteArrayResource(result.data()));
    }

    private String extractAttachmentToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Attachment ")) {
            throw new io.autoint.exception.UnauthorizedException("Attachment authorization token is required.");
        }
        return authorization.substring("Attachment ".length()).trim();
    }

    private boolean isInlineContent(String mimeType) {
        if (mimeType == null) {
            return false;
        }
        String normalized = mimeType.toLowerCase();
        return normalized.startsWith("image/")
            || normalized.startsWith("video/")
            || normalized.startsWith("audio/")
            || normalized.equals("application/pdf");
    }
}
