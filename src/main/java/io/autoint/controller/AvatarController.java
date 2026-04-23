// add authorization as pre-authorize for all controller or each endpoint
// store avatar as binary in DataBase

package io.autoint.controller;

import io.autoint.model.dto.response.AvatarUploadResponse;
import io.autoint.service.AvatarService;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/users/me")
public class AvatarController {

    private final AvatarService avatarService;

    public AvatarController(AvatarService avatarService) {
        this.avatarService = avatarService;
    }

    // ⚠️ REVIEW LATER: controller depends on storage strategy decision and auth module

    // This is temporary until authentication is integrated. After auth is ready, the better pattern is:
        //Client sends Authorization bearer token
        //Server extracts user id from the authenticated principal/security context
        //Remove manual X-User-Id from controllers


    @PostMapping("/avatar")
    public ResponseEntity<AvatarUploadResponse> uploadAvatar(@RequestHeader("X-User-Id") UUID userId,
                                                             @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(avatarService.uploadAvatar(userId, file));
    }

    @DeleteMapping("/avatar")
    public ResponseEntity<Void> deleteAvatar(@RequestHeader("X-User-Id") UUID userId) {
        avatarService.deleteAvatar(userId);
        return ResponseEntity.noContent().build();
    }
}
