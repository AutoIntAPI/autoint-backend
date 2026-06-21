package io.autoint.dto.invitation;

import jakarta.validation.constraints.NotBlank;

public record InvitationTokenRequest(
        @NotBlank(message = "Token is required")
        String token) {
}
