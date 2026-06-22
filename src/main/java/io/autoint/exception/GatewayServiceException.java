package io.autoint.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class GatewayServiceException extends RuntimeException {
    private final HttpStatus status;

    public GatewayServiceException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
