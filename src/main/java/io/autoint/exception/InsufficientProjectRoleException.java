package io.autoint.exception;

public class InsufficientProjectRoleException extends ForbiddenActionException {
    public InsufficientProjectRoleException(String message) {
        super(message);
    }
}
