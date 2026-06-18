package io.autoint.service.user;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import io.autoint.enums.AttachmentServiceOwner;
import io.autoint.exception.NotFoundException;
import io.autoint.dto.attachment.AttachmentUploadRequest;
import io.autoint.dto.attachment.AttachmentDownloadResult;
import io.autoint.dto.attachment.AttachmentResponse;
import io.autoint.dto.attachment.AvatarUploadResponse;
import io.autoint.entity.Attachment;
import io.autoint.entity.User;
import io.autoint.repository.attachment.AttachmentRepository;
import io.autoint.repository.user.UserRepository;
import io.autoint.service.attachment.AttachmentService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AvatarService {

    private static final long MAX_AVATAR_SIZE_BYTES = 5L * 1024 * 1024;
    private static final Set<String> SUPPORTED_IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final UserRepository userRepository;
    private final AttachmentService attachmentService;
    private final AttachmentRepository attachmentRepository;


    public AvatarUploadResponse uploadAvatar(UUID userId, MultipartFile file) {
        validateFile(file);

        User user = userRepository.findById(userId)
            .orElseThrow(() -> new NotFoundException("User not found: " + userId));

        byte[] avatarData;
        try {
            avatarData = file.getBytes();
        } catch (IOException ex) {
            throw new IllegalArgumentException("Failed to read avatar file.");
        }

        AttachmentUploadRequest uploadRequest = new AttachmentUploadRequest(
            file.getOriginalFilename(),
            file.getContentType(),
            AttachmentServiceOwner.USER_AVATAR,
            userId
        );

        AttachmentResponse attachmentResponse = attachmentService.upload(uploadRequest, avatarData);
        String avatarUrl = attachmentResponse.previewUrl();

        user.setAvatarUrl(avatarUrl);
        user.setAvatarData(null);
        user.setAvatarContentType(null);
        user.setAvatarFileName(null);
        userRepository.save(user);

        return AvatarUploadResponse.builder()
            .avatarUrl(avatarUrl)
            .build();
    }

    public byte[] getAvatarImage(UUID userId) {
        return getAvatarDownloadResult(userId).data();
    }

    public String getAvatarContentType(UUID userId) {
        return getAvatarDownloadResult(userId).mimeType();
    }

    public void deleteAvatar(UUID userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new NotFoundException("User not found: " + userId));

        List<Attachment> attachments = attachmentRepository.findByOwnerIdAndServiceOwner(userId, AttachmentServiceOwner.USER_AVATAR);

        if(attachments.size() == 0){
            throw new NotFoundException("Avatar not found for user: " + userId);
        }
        
        attachmentService.deleteByOwner(userId, AttachmentServiceOwner.USER_AVATAR);
        user.setAvatarData(null);
        user.setAvatarContentType(null);
        user.setAvatarFileName(null);
        user.setAvatarUrl(null);
        userRepository.save(user);
    }

    public AttachmentDownloadResult getAvatarDownloadResult(UUID userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new NotFoundException("User not found: " + userId));

        String avatarUrl = user.getAvatarUrl();
        if (avatarUrl == null || avatarUrl.isBlank()) {
            throw new NotFoundException("Avatar not found for user: " + userId);
        }

        AttachmentReference reference = parseAttachmentReference(avatarUrl, userId);
        return attachmentService.download(reference.id(), reference.token());
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Avatar file is required.");
        }

        if (file.getSize() > MAX_AVATAR_SIZE_BYTES) {
            throw new IllegalArgumentException("Avatar file exceeds 5MB limit.");
        }

        String contentType = file.getContentType();
        if (contentType == null || !SUPPORTED_IMAGE_TYPES.contains(contentType.toLowerCase())) {
            throw new IllegalArgumentException("Only JPG, PNG, and WEBP avatars are supported.");
        }
    }

    private AttachmentReference parseAttachmentReference(String avatarUrl, UUID userId) {
        try {
            URI uri = URI.create(avatarUrl);
            String path = uri.getPath();
            if (path == null || path.isBlank()) {
                throw new NotFoundException("Avatar not found for user: " + userId);
            }

            String[] segments = path.split("/");
            String idSegment = segments[segments.length - 1];
            UUID attachmentId = UUID.fromString(idSegment);
            String token = extractToken(uri.getQuery());
            if (token == null || token.isBlank()) {
                throw new NotFoundException("Avatar not found for user: " + userId);
            }

            return new AttachmentReference(attachmentId, token);
        } catch (IllegalArgumentException ex) {
            throw new NotFoundException("Avatar not found for user: " + userId);
        }
    }

    private String extractToken(String query) {
        if (query == null || query.isBlank()) {
            return null;
        }

        String[] pairs = query.split("&");
        for (String pair : pairs) {
            int index = pair.indexOf('=');
            if (index > 0 && "token".equals(pair.substring(0, index))) {
                return pair.substring(index + 1);
            }
        }

        return null;
    }

    private record AttachmentReference(UUID id, String token) {
    }
}
