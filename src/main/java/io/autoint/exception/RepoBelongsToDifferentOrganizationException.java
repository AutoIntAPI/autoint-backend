package io.autoint.exception;

public class RepoBelongsToDifferentOrganizationException extends RuntimeException {

    public RepoBelongsToDifferentOrganizationException(String message) {
        super(message);
    }
}