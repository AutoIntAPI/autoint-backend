package io.autoint.service.gateway;

import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
final class GatewayClientSupport {
    private GatewayClientSupport() {}

    static RestClient create(String baseUrl, Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    static ResponseStatusException translate(String operation, RestClientException exception) {
        if (exception instanceof RestClientResponseException responseException) {
            String responseBody = sanitizeBody(responseException.getResponseBodyAsString());
            log.warn(
                    "Gateway operation returned HTTP error. operation={}, statusCode={}, statusText={}, responseBody={}",
                    operation,
                    responseException.getStatusCode().value(),
                    responseException.getStatusText(),
                    responseBody);
            return internalServerError(
                    operation + " failed through the gateway (HTTP " + responseException.getStatusCode().value() + ").");
        }
        Throwable cause = exception.getCause();
        log.warn("Gateway operation failed before receiving a response. operation={}, exceptionType={}, causeType={}, message={}",
                operation,
                exception.getClass().getSimpleName(),
                cause == null ? null : cause.getClass().getSimpleName(),
                exception.getMessage());
        return internalServerError(operation + " failed because the gateway is unavailable.");
    }

    private static ResponseStatusException internalServerError(String reason) {
        return new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, reason);
    }

    private static String sanitizeBody(String body) {
        if (body == null || body.isBlank()) {
            return "<empty>";
        }
        String compact = body.replaceAll("\\s+", " ").trim();
        return compact.length() > 500 ? compact.substring(0, 500) + "…" : compact;
    }
}
