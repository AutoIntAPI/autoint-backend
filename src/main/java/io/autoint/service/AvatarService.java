package io.autoint.service;

import io.autoint.exception.AvatarNotFoundException;
import io.autoint.exception.UserNotFoundException;
import io.autoint.model.dto.response.AvatarUploadResponse;
import io.autoint.model.entity.User;
import io.autoint.repository.UserRepository;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.net.URI;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import io.autoint.enums.AttachmentServiceOwner;
import io.autoint.exception.AvatarNotFoundException;
import io.autoint.exception.UserNotFoundException;
import io.autoint.model.dto.request.AttachmentUploadRequest;
import io.autoint.model.dto.response.AttachmentDownloadResult;
import io.autoint.model.dto.response.AttachmentResponse;
import io.autoint.model.dto.response.AvatarUploadResponse;
import io.autoint.model.entity.User;
import io.autoint.repository.UserRepository;

@Service
public class AvatarService {

    private static final long MAX_AVATAR_SIZE_BYTES = 5L * 1024 * 1024;
    private static final Set<String> SUPPORTED_IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final UserRepository userRepository;
    private final AttachmentService attachmentService;

    public AvatarService(UserRepository userRepository, AttachmentService attachmentService) {
        this.userRepository = userRepository;
        this.attachmentService = attachmentService;
    }

    public AvatarUploadResponse uploadAvatar(UUID userId, MultipartFile file) {
        validateFile(file);

        User user = userRepository.findById(userId)
            .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));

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
            .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));

        attachmentService.deleteByOwner(userId, AttachmentServiceOwner.USER_AVATAR);
        user.setAvatarData(null);
        user.setAvatarContentType(null);
        user.setAvatarFileName(null);
        user.setAvatarUrl(null);
        userRepository.save(user);
    }

    public AttachmentDownloadResult getAvatarDownloadResult(UUID userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));

        String avatarUrl = user.getAvatarUrl();
        if (avatarUrl == null || avatarUrl.isBlank()) {
            throw new AvatarNotFoundException("Avatar not found for user: " + userId);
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
                throw new AvatarNotFoundException("Avatar not found for user: " + userId);
            }

            String[] segments = path.split("/");
            String idSegment = segments[segments.length - 1];
            UUID attachmentId = UUID.fromString(idSegment);
            String token = extractToken(uri.getQuery());
            if (token == null || token.isBlank()) {
                throw new AvatarNotFoundException("Avatar not found for user: " + userId);
            }

            return new AttachmentReference(attachmentId, token);
        } catch (IllegalArgumentException ex) {
            throw new AvatarNotFoundException("Avatar not found for user: " + userId);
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
