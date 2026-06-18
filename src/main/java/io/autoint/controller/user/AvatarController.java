// add authorization as pre-authorize for all controller or each endpoint
// store avatar as binary in DataBase

package io.autoint.controller.user;

import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.autoint.dto.attachment.AttachmentDownloadResult;
import io.autoint.dto.attachment.AvatarUploadResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.user.AvatarService;


@RestController
@RequestMapping("/api/users")
public class AvatarController {

    private final AvatarService avatarService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    public AvatarController(AvatarService avatarService,
                            AuthenticatedUserContextService authenticatedUserContextService) {
        this.avatarService = avatarService;
        this.authenticatedUserContextService = authenticatedUserContextService;
    }

    // ⚠️ REVIEW LATER: controller depends on storage strategy decision and auth module

    // This is temporary until authentication is integrated. After auth is ready, the better pattern is:
        //Client sends Authorization bearer token
        //Server extracts user id from the authenticated principal/security context
        //Remove manual X-User-Id from controllers


    @PostMapping("/me/avatar")
    public ResponseEntity<AvatarUploadResponse> uploadAvatar(@RequestParam(value = "file", required = true) MultipartFile file) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(avatarService.uploadAvatar(userId, file));
    }

    @DeleteMapping("/me/avatar")
    public ResponseEntity<Void> deleteAvatar() {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        avatarService.deleteAvatar(userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/avatar/image")
    public ResponseEntity<byte[]> getAvatarImage() {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        AttachmentDownloadResult downloadResult = avatarService.getAvatarDownloadResult(userId);

        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_TYPE, MediaType.parseMediaType(downloadResult.mimeType()).toString())
            .body(downloadResult.data());
    }
}
