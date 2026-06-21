package io.autoint.dto.api;

import java.time.Instant;
import java.util.List;

public record ApiMeta(
		Instant timestamp,
		String requestId,
		String code,
		List<FieldError> fieldErrors) {
}
