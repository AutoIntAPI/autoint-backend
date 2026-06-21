package io.autoint.dto.api;

public record FieldError(
		String field,
		String code,
		String message) {
}
