package io.autoint.constant;

public final class ProjectConstants {

    private ProjectConstants() {
    }

    public static final int MAX_NAME_LENGTH = 100;
    public static final int MIN_NAME_LENGTH = 3;
    public static final int MAX_DESCRIPTION_LENGTH = 2000;

    // Project Member Constants
    public static final String PROJECT_MEMBER_NOT_FOUND = "Project member not found";
    public static final String PROJECT_MEMBER_ALREADY_EXISTS = "Member is already in the project";
    public static final String PROJECT_MEMBER_CANNOT_BE_OWNER = "A project can only have one owner. Transfer ownership instead.";
    public static final String PROJECT_MEMBER_OWNER_CANNOT_DOWNGRADE = "Project owner cannot downgrade their own role.";
    public static final String PROJECT_MEMBER_CANNOT_REMOVE_LAST_OWNER = "Cannot remove the last project owner.";
}