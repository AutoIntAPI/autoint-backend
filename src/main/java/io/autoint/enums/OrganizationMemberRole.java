package io.autoint.enums;

public enum OrganizationMemberRole {
    OWNER, // auto-assigned on org creation
    ADMIN, // can create projects, crud members
    MEMBER // can be added to projects, that's it
}
