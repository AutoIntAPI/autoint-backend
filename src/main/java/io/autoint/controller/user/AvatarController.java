// add authorization as pre-authorize for all controller or each endpoint
// store avatar as binary in DataBase

package io.autoint.controller.user;

import java.util.UUID;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaTypeFactory;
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
import io.autoint.dto.shared.MessageResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.user.AvatarService;
import lombok.RequiredArgsConstructor;


@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class AvatarController {

    private final AvatarService avatarService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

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
    public ResponseEntity<MessageResponse> deleteAvatar() {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        avatarService.deleteAvatar(userId);
        return ResponseEntity.ok(MessageResponse.builder().message("Avatar deleted successfully.").build());
    }

    @GetMapping("/me/avatar")
    public ResponseEntity<ByteArrayResource> getAvatarImage() {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        AttachmentDownloadResult downloadResult = avatarService.getAvatarDownloadResult(userId);

        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(downloadResult.mimeType()))
            .contentLength(downloadResult.length())
            .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + downloadResult.filename() + "\"")
            .header(HttpHeaders.CACHE_CONTROL, "no-store, max-age=0")
            .body(new ByteArrayResource(downloadResult.data()));
    }
}
