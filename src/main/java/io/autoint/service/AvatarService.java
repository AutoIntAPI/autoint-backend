package io.autoint.service;

import io.autoint.model.dto.response.AvatarUploadResponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AvatarService {

    // ⚠️ REVIEW LATER: entire file — storage strategy not decided (S3/Cloudinary/local)
    // ⚠️ REVIEW LATER: image resize and optimization logic depend on storage choice

    public AvatarUploadResponse uploadAvatar(UUID userId, MultipartFile file) {
        throw new UnsupportedOperationException("Avatar storage strategy is not configured yet.");
    }

    public void deleteAvatar(UUID userId) {
        throw new UnsupportedOperationException("Avatar storage strategy is not configured yet.");
    }
}
