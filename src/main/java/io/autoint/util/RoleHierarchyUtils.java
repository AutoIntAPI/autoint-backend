// review later TODO

package io.autoint.util;

import io.autoint.enums.OrgRole;
import io.autoint.enums.ProjectRole;

public class RoleHierarchyUtils {

    private RoleHierarchyUtils() {}

    /**
     * OrgRole hierarchy: ORG_OWNER > ORG_ADMIN > DEVELOPER > VIEWER
     * Returns true if actual role meets or exceeds minimum.
     */
    public static boolean hasMinimumOrgRole(OrgRole actual, OrgRole minimum) {
        return orgLevel(actual) >= orgLevel(minimum);
    }

    /**
     * ProjectRole hierarchy: PROJECT_OWNER > PROJECT_ADMIN > CONTRIBUTOR > VIEWER
     * Returns true if actual role meets or exceeds minimum.
     */
    public static boolean hasMinimumProjectRole(ProjectRole actual, ProjectRole minimum) {
        return projectLevel(actual) >= projectLevel(minimum);
    }

    private static int orgLevel(OrgRole role) {
        return switch (role) {
            case ORG_OWNER -> 4;
            case ORG_ADMIN -> 3;
            case DEVELOPER -> 2;
            case VIEWER -> 1;
        };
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
