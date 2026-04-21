package io.autoint.exception;

public class ForbiddenActionException extends RuntimeException {

    public ForbiddenActionException(String message) {
        super(message);
    }

    // ⚠️ REVIEW LATER: RBAC rules not finalized — update conditions here once roles are defined
}
