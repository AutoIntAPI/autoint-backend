package io.autoint.dto.attachment;

import java.util.UUID;

import io.autoint.enums.AttachmentServiceOwner;

public record AttachmentUploadRequest(
    String filename,
    String mimeType,
    AttachmentServiceOwner serviceOwner,
    UUID ownerId
) {
}
