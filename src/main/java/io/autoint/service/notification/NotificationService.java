package io.autoint.service.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.dto.integration.TestEmailRequest;
import io.autoint.dto.integration.TestIntegrationResponse;
import io.autoint.dto.repo.IntegrationStatusResponse;
import io.autoint.dto.user.UserPreferencesResponse;
import io.autoint.entity.User;
import io.autoint.entity.UserPreferences;
import io.autoint.enums.IntegrationType;
import io.autoint.enums.NotificationCategory;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.user.UserPreferencesRepository;
import io.autoint.repository.user.UserRepository;
import io.autoint.service.email.EmailService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@AllArgsConstructor
@Slf4j
public class NotificationService {

    private final UserPreferencesRepository userPreferencesRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;

    // ── Dispatch ──────────────────────────────────────────────────────────────

    /**
     * Dispatches a notification to a user through whichever channels they have
     * enabled,
     * gated by the notification category:
     * <ul>
     * <li>{@link NotificationCategory#BREAKING_CHANGE} — also requires
     * {@code breakingChangeAlerts} to be on</li>
     * <li>{@link NotificationCategory#GENERAL} — only the base email toggle is checked</li>
     * </ul>
     * Runs asynchronously so callers (event listeners) are never blocked by I/O.
     */
    @Async
    public void sendNotification(UUID userId, NotificationCategory category, String subject, String body) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            log.warn("sendNotification: user {} not found, skipping", userId);
            return;
        }

        UserPreferences prefs = userPreferencesRepository.findByUserId(userId)
                .orElse(null);

        // No preferences row means the user has never touched their settings —
        // fall back to the entity defaults.
        boolean emailOn = prefs == null || prefs.isEmailNotifications();
        boolean breakingAlertsOn = prefs == null || prefs.isBreakingChangeAlerts();

        if (category == NotificationCategory.BREAKING_CHANGE && !breakingAlertsOn) {
            log.debug("sendNotification: user {} has breakingChangeAlerts disabled, skipping", userId);
            return;
        }

        if (emailOn && user.getEmail() != null) {
            emailService.sendNotificationEmail(user.getEmail(), subject, body);
        }
    }

    // ── Notification settings ─────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public UserPreferencesResponse getNotificationSettings(UUID userId) {
        UserPreferences prefs = getOrCreatePreferences(userId);
        return toPreferencesResponse(prefs);
    }

    public TestIntegrationResponse testEmail(TestEmailRequest request) {
        emailService.sendTestEmail(request.getEmail());
        return TestIntegrationResponse.builder()
                .success(true)
                .message("Test email sent to " + request.getEmail() + ".")
                .build();
    }

    @Transactional(readOnly = true)
    public List<IntegrationStatusResponse> listIntegrations(UUID userId) {
        UserPreferences prefs = getOrCreatePreferences(userId);
        User user = findUserById(userId);

        List<IntegrationStatusResponse> integrations = new ArrayList<>();

        integrations.add(IntegrationStatusResponse.builder()
                .type(IntegrationType.EMAIL)
                .enabled(prefs.isEmailNotifications())
                .detail(user.getEmail())
                .build());

        return integrations;
    }

    @Transactional
    public void removeIntegration(UUID userId, IntegrationType type) {
        UserPreferences prefs = getOrCreatePreferences(userId);

        if (type == IntegrationType.EMAIL) {
            prefs.setEmailNotifications(false);
        }

        userPreferencesRepository.save(prefs);
    }

    // ── private helpers ───────────────────────────────────────────────────────

    private UserPreferences getOrCreatePreferences(UUID userId) {
        return userPreferencesRepository.findByUserId(userId)
                .orElseGet(() -> userPreferencesRepository.save(
                        UserPreferences.builder().userId(userId).build()));
    }

    private User findUserById(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found: " + userId));
    }

    private UserPreferencesResponse toPreferencesResponse(UserPreferences prefs) {
        return UserPreferencesResponse.builder()
                .theme(prefs.getTheme())
                .emailNotifications(prefs.isEmailNotifications())
                .breakingChangeAlerts(prefs.isBreakingChangeAlerts())
                .weeklyDigest(prefs.isWeeklyDigest())
                .build();
    }
}
