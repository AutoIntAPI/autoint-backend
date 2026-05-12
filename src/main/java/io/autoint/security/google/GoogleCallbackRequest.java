package io.autoint.security.google;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class GoogleCallbackRequest {

    @NotBlank(message = "Authorization code is required")
    private String code;
}
