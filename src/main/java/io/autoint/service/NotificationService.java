package io.autoint.service;

import io.autoint.enums.IntegrationType;
import io.autoint.exception.UserNotFoundException;
import io.autoint.model.dto.request.ConfigureSlackRequest;
import io.autoint.model.dto.request.TestEmailRequest;
import io.autoint.model.dto.request.TestSlackRequest;
import io.autoint.model.dto.response.IntegrationStatusResponse;
import io.autoint.model.dto.response.TestIntegrationResponse;
import io.autoint.model.dto.response.UserPreferencesResponse;
import io.autoint.model.entity.User;
import io.autoint.model.entity.UserPreferences;
import io.autoint.repository.UserPreferencesRepository;
import io.autoint.repository.UserRepository;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@AllArgsConstructor
public class NotificationService {

    private final UserPreferencesRepository userPreferencesRepository;
    private final UserRepository userRepository;
    private final SlackService slackService;
    private final EmailService emailService;

    // ── Notification settings ─────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public UserPreferencesResponse getNotificationSettings(UUID userId) {
        UserPreferences prefs = getOrCreatePreferences(userId);
        return toPreferencesResponse(prefs);
    }

    // ── Integrations ──────────────────────────────────────────────────────────

    @Transactional
    public UserPreferencesResponse configureSlack(UUID userId, ConfigureSlackRequest request) {
        UserPreferences prefs = getOrCreatePreferences(userId);
        prefs.setSlackWebhookUrl(request.getWebhookUrl().trim());
        prefs.setSlackNotifications(true);
        return toPreferencesResponse(userPreferencesRepository.save(prefs));
    }

    public TestIntegrationResponse testSlack(TestSlackRequest request) {
        slackService.sendMessage(request.getWebhookUrl(),
                "AutoInt — Slack integration test. If you see this, it's working!");
        return TestIntegrationResponse.builder()
                .success(true)
                .message("Test message delivered to Slack successfully.")
                .build();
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

        integrations.add(IntegrationStatusResponse.builder()
                .type(IntegrationType.SLACK)
                .enabled(prefs.isSlackNotifications() && prefs.getSlackWebhookUrl() != null)
                .detail(maskWebhookUrl(prefs.getSlackWebhookUrl()))
                .build());

        return integrations;
    }

    @Transactional
    public void removeIntegration(UUID userId, IntegrationType type) {
        UserPreferences prefs = getOrCreatePreferences(userId);

        switch (type) {
            case SLACK -> {
                prefs.setSlackWebhookUrl(null);
                prefs.setSlackNotifications(false);
            }
            case EMAIL -> prefs.setEmailNotifications(false);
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
                .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));
    }

    private String maskWebhookUrl(String url) {
        if (url == null) return null;
        int lastSlash = url.lastIndexOf('/');
        if (lastSlash > 0 && lastSlash < url.length() - 1) {
            return url.substring(0, lastSlash + 1) + "***";
        }
        return "***";
    }

    private UserPreferencesResponse toPreferencesResponse(UserPreferences prefs) {
        return UserPreferencesResponse.builder()
                .theme(prefs.getTheme())
                .emailNotifications(prefs.isEmailNotifications())
                .slackNotifications(prefs.isSlackNotifications())
                .breakingChangeAlerts(prefs.isBreakingChangeAlerts())
                .weeklyDigest(prefs.isWeeklyDigest())
                .slackWebhookUrl(prefs.getSlackWebhookUrl())
                .build();
    }
}
