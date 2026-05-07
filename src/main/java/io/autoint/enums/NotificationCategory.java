package io.autoint.enums;

/**
 * Classifies an outbound notification so that {@code NotificationService}
 * can apply the appropriate user-preference gate before dispatching.
 *
 * <ul>
 *   <li>{@link #BREAKING_CHANGE} — requires both the channel toggle
 *       (email / Slack) AND {@code breakingChangeAlerts} to be enabled.</li>
 *   <li>{@link #GENERAL} — only the channel toggle is checked.</li>
 * </ul>
 */
public enum NotificationCategory {
    GENERAL,
    BREAKING_CHANGE
}
