package io.autoint.exception;

public class RepoAlreadyConnectedException extends RuntimeException {
    public RepoAlreadyConnectedException(String message) {
        super(message);
    }
}
