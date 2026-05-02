package io.autoint.exception;

public class InvalidRepoCredentialsException extends RuntimeException {
    public InvalidRepoCredentialsException(String message) {
        super(message);
    }
}
