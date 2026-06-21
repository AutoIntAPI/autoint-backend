package io.autoint.dto.attachment;

import java.time.Instant;
import java.util.UUID;

import io.autoint.enums.AttachmentServiceOwner;

public record AttachmentResponse(
        UUID id,
        String filename,
        String mimeType,
        AttachmentServiceOwner serviceOwner,
        UUID ownerId,
        Instant createdAt,
        String previewUrl,
        String downloadToken) {
}
