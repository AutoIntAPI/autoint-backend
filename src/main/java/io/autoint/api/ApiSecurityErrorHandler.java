package io.autoint.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.autoint.dto.api.ApiResponse;
import io.autoint.dto.api.FieldError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ApiSecurityErrorHandler {

    private final ObjectMapper objectMapper;
    private final ApiResponseFactory apiResponseFactory;

    public void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ApiResponse<Void> body = apiResponseFactory.failure(request, code, message, List.<FieldError>of());
        objectMapper.writeValue(response.getWriter(), body);
    }
}
