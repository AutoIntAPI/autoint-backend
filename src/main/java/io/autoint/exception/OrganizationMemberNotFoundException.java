package io.autoint.exception;

public class OrganizationMemberNotFoundException extends RuntimeException {

    public OrganizationMemberNotFoundException(String message) {
        super(message);
    }
}