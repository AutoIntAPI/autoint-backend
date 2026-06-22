package io.autoint.dto.pullrequest;

import jakarta.validation.constraints.NotBlank;

public record ResumeFixRequest(@NotBlank String decision, String notes) {}
