package io.autoint.util;

import io.autoint.enums.ProjectRole;

public class RoleHierarchyUtils {

    private RoleHierarchyUtils() {}

    /**
     * ProjectRole hierarchy: PROJECT_OWNER > PROJECT_ADMIN > CONTRIBUTOR > VIEWER
     * Returns true if actual role meets or exceeds minimum.
     */
    public static boolean hasMinimumProjectRole(ProjectRole actual, ProjectRole minimum) {
        return projectLevel(actual) >= projectLevel(minimum);
    }

    private static int projectLevel(ProjectRole role) {
        return switch (role) {
            case PROJECT_OWNER -> 4;
            case PROJECT_ADMIN -> 3;
            case CONTRIBUTOR -> 2;
            case VIEWER -> 1;
        };
    }
}
