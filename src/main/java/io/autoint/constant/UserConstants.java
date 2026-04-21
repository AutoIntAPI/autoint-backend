package io.autoint.constant;

import java.util.List;

public final class UserConstants {

    public static final long MAX_AVATAR_SIZE_BYTES = 5L * 1024L * 1024L;
    public static final List<String> ALLOWED_AVATAR_TYPES = List.of("jpg", "png", "webp");
    public static final int INVITATION_EXPIRY_DAYS = 7;
    public static final int MAX_INVITES_PER_HOUR = 20;
    public static final int MAX_RESENDS_PER_HOUR = 5;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    private UserConstants() {
    }
}
