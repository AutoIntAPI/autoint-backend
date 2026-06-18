package io.autoint.dto.attachment;

public record AttachmentDownloadResult(
    byte[] data,
    String mimeType,
    String filename
) {
}
