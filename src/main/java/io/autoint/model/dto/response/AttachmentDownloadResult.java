package io.autoint.model.dto.response;

public record AttachmentDownloadResult(
    byte[] data,
    String mimeType,
    String filename
) {
}
