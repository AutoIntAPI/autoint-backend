package io.autoint.exception;

public class OrganizationMembershipNotFoundException extends RuntimeException {

    public OrganizationMembershipNotFoundException(String message) {
        super(message);
    }
}