package io.autoint.exception;

public class RepoNotConnectedException extends RuntimeException {
    public RepoNotConnectedException(String message) {
        super(message);
    }
}
