package io.autoint.model.dto.request;

import java.util.UUID;

import io.autoint.enums.AttachmentServiceOwner;

public record AttachmentUploadRequest(
    String filename,
    String mimeType,
    AttachmentServiceOwner serviceOwner,
    UUID ownerId
) {
}
