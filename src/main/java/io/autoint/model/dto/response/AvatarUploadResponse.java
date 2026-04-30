package io.autoint.model.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AvatarUploadResponse {

    private String avatarUrl;
    // ⚠️ REVIEW LATER: avatarUrl will be CDN URL — depends on storage strategy decision
}
