package io.autoint.dto.attachment;

public record AttachmentDownloadResult(
        byte[] data,
        String mimeType,
        String filename) {
    public long length() {
        return data == null ? 0L : data.length;
    }
}
