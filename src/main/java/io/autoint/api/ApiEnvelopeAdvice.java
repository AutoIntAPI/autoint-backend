package io.autoint.api;

import io.autoint.dto.api.ApiResponse;
import io.autoint.dto.shared.MessageResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@ControllerAdvice(annotations = Controller.class)
@RequiredArgsConstructor
public class ApiEnvelopeAdvice implements ResponseBodyAdvice<Object> {

    private final ApiResponseFactory apiResponseFactory;

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(
            Object body,
            MethodParameter returnType,
            MediaType selectedContentType,
            Class<? extends HttpMessageConverter<?>> selectedConverterType,
            ServerHttpRequest request,
            ServerHttpResponse response) {
        if (!(request instanceof ServletServerHttpRequest servletRequest)) {
            return body;
        }

        if (body == null && !isJsonLike(selectedContentType)) {
            return null;
        }

        if (body instanceof ApiResponse<?> || body instanceof Resource || body instanceof byte[]
                || body instanceof StreamingResponseBody) {
            return body;
        }

        HttpServletRequest httpServletRequest = servletRequest.getServletRequest();
        if (isSpringdocRequest(httpServletRequest)) {
            return body;
        }

        if (body instanceof MessageResponse messageResponse) {
            return apiResponseFactory.successMessage(httpServletRequest, messageResponse.message());
        }

        if (!isJsonLike(selectedContentType)) {
            return body;
        }

        return apiResponseFactory.success(httpServletRequest, body, null);
    }

    private boolean isSpringdocRequest(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/api-docs")
                || path.startsWith("/v3/api-docs")
                || path.startsWith("/swagger-ui")
                || path.equals("/swagger-ui.html");
    }

    private boolean isJsonLike(MediaType mediaType) {
        if (mediaType == null) {
            return true;
        }
        return MediaType.APPLICATION_JSON.includes(mediaType)
                || mediaType.getSubtype().toLowerCase().contains("json");
    }
}
