package io.autoint.exception;

public class RepoAlreadyDisconnectedException extends RuntimeException {
    public RepoAlreadyDisconnectedException(String message) {
        super(message);
    }
}
