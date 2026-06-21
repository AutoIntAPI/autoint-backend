package io.autoint.constant;

public final class RepoConstants {

    public static final String DEFAULT_BRANCH = "main";

    public static final String WEBHOOK_BASE_PATH_GITHUB = "/api/v1/webhooks/github";

    public static final String WEBHOOK_BASE_PATH_GITLAB = "/api/v1/webhooks/gitlab";

    // ⚠️ REVIEW LATER: BASE_URL for webhook URL construction — read from
    // application.yml once env config is finalized
}
