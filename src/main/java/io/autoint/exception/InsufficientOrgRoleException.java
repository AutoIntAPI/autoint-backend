package io.autoint.exception;

public class InsufficientOrgRoleException extends ForbiddenActionException {
    public InsufficientOrgRoleException(String message) {
        super(message);
    }
}
