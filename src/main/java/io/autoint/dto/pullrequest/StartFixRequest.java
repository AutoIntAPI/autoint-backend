package io.autoint.dto.pullrequest;

import jakarta.validation.constraints.NotBlank;

public record StartFixRequest(@NotBlank String downstreamServiceId) {}
