package io.autoint.exception;

public class RepoAlreadyLinkedException extends RuntimeException {

    public RepoAlreadyLinkedException(String message) {
        super(message);
    }
}