package io.autoint.dto.api;

public record ApiResponse<T>(
		boolean success,
		T data,
		String message,
		ApiMeta meta) {
}
