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

@Service
public class AvatarService {

    private static final long MAX_AVATAR_SIZE_BYTES = 5L * 1024 * 1024;
    private static final Set<String> SUPPORTED_IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final UserRepository userRepository;

    public AvatarService(UserRepository userRepository) {
        this.userRepository = userRepository;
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

        user.setAvatarData(avatarData);
        user.setAvatarContentType(file.getContentType());
        user.setAvatarFileName(file.getOriginalFilename());

        String avatarUrl = "/users/avatar/image";
        user.setAvatarUrl(avatarUrl);
        userRepository.save(user);

        return AvatarUploadResponse.builder()
            .avatarUrl(avatarUrl)
            .build();
    }

    public byte[] getAvatarImage(UUID userId) {
        byte[] avatarData = userRepository.findAvatarDataByUserId(userId)
            .orElseGet(() -> {
                assertUserExists(userId);
                return null;
            });

        if (avatarData == null || avatarData.length == 0) {
            throw new AvatarNotFoundException("Avatar not found for user: " + userId);
        }

        return avatarData;
    }

    public String getAvatarContentType(UUID userId) {
        String contentType = userRepository.findAvatarContentTypeByUserId(userId)
            .orElseGet(() -> {
                assertUserExists(userId);
                return null;
            });

        if (contentType == null || contentType.isBlank()) {
            throw new AvatarNotFoundException("Avatar not found for user: " + userId);
        }

        return contentType;
    }

    public void deleteAvatar(UUID userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));

        user.setAvatarData(null);
        user.setAvatarContentType(null);
        user.setAvatarFileName(null);
        user.setAvatarUrl(null);
        userRepository.save(user);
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

    private void assertUserExists(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFoundException("User not found: " + userId);
        }
    }
}
