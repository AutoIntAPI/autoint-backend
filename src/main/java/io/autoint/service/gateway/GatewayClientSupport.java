package io.autoint.service.gateway;

import io.autoint.exception.GatewayServiceException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

final class GatewayClientSupport {
    private GatewayClientSupport() {}

    static RestClient create(String baseUrl, Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    static GatewayServiceException translate(String operation, RestClientException exception) {
        if (exception instanceof RestClientResponseException responseException) {
            HttpStatus status = responseException.getStatusCode().is5xxServerError()
                    ? HttpStatus.BAD_GATEWAY
                    : HttpStatus.SERVICE_UNAVAILABLE;
            return new GatewayServiceException(status,
                    operation + " failed through the gateway (HTTP " + responseException.getStatusCode().value() + ").");
        }
        Throwable cause = exception.getCause();
        HttpStatus status = cause instanceof SocketTimeoutException
                ? HttpStatus.GATEWAY_TIMEOUT
                : HttpStatus.BAD_GATEWAY;
        return new GatewayServiceException(status, operation + " failed because the gateway is unavailable.");
    }
}
