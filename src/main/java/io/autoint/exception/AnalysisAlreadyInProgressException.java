package io.autoint.exception;

public class AnalysisAlreadyInProgressException extends RuntimeException {
    public AnalysisAlreadyInProgressException(String message) {
        super(message);
    }
}
