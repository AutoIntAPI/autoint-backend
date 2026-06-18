package io.autoint.controller.attachment;

import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.attachment.AttachmentDownloadResult;
import io.autoint.service.attachment.AttachmentService;

@RestController
@RequestMapping("/api/attachments")
public class AttachmentController {

    private final AttachmentService attachmentService;

    public AttachmentController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<byte[]> downloadAttachment(@PathVariable UUID id, @RequestParam(value = "token",required = true) String token) {
        AttachmentDownloadResult result = attachmentService.download(id, token);

        boolean inline = isInlineContent(result.mimeType());
        ContentDisposition disposition = inline
            ? ContentDisposition.inline().build()
            : ContentDisposition.attachment().filename(result.filename()).build();

        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(result.mimeType()))
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .body(result.data());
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
