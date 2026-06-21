package io.autoint.api;

import io.autoint.dto.api.ApiMeta;
import io.autoint.dto.api.ApiResponse;
import io.autoint.dto.api.FieldError;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ApiResponseFactory {

    public <T> ApiResponse<T> success(HttpServletRequest request, T data, String message) {
        return new ApiResponse<>(true, data, message, meta(request, null, List.of()));
    }

    public ApiResponse<Void> successMessage(HttpServletRequest request, String message) {
        return success(request, null, message);
    }

    public ApiResponse<Void> failure(
            HttpServletRequest request,
            String code,
            String message,
            List<FieldError> fieldErrors) {
        return new ApiResponse<>(false, null, message, meta(request, code, fieldErrors));
    }

    private ApiMeta meta(HttpServletRequest request, String code, List<FieldError> fieldErrors) {
        Object requestId = request.getAttribute(ApiRequestContext.REQUEST_ID_ATTRIBUTE);
        return new ApiMeta(
                Instant.now(),
                requestId == null ? null : requestId.toString(),
                code,
                fieldErrors == null ? List.of() : List.copyOf(fieldErrors));
    }
}
