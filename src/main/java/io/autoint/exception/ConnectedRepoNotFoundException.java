package io.autoint.exception;

public class ConnectedRepoNotFoundException extends RuntimeException {
    public ConnectedRepoNotFoundException(String message) {
        super(message);
    }
}
