package io.autoint.service.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.dto.integration.TestEmailRequest;
import io.autoint.dto.integration.TestIntegrationResponse;
import io.autoint.dto.notification.NotificationResponse;
import io.autoint.dto.repo.IntegrationStatusResponse;
import io.autoint.dto.user.UserPreferencesResponse;
import io.autoint.entity.Notification;
import io.autoint.entity.User;
import io.autoint.entity.UserPreferences;
import io.autoint.enums.IntegrationType;
import io.autoint.enums.NotificationType;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.notification.NotificationRepository;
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
    private final NotificationRepository notificationRepository;
    private final EmailService emailService;

    @Async
    @Transactional
    public void sendNotification(UUID userId, NotificationType type, String subject, String body) {
        sendNotification(userId, type, subject, body, false);
    }

    @Async
    @Transactional
    public void sendNotification(UUID userId, NotificationType type, String subject, String body, boolean mandatory) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            log.warn("sendNotification: user {} not found, skipping", userId);
            return;
        }

        Notification notification = Notification.builder()
                .userId(userId)
                .type(type)
                .title(subject)
                .description(body)
                .build();
        notificationRepository.save(notification);

        UserPreferences prefs = userPreferencesRepository.findByUserId(userId)
                .orElse(null);

        boolean emailOn = prefs == null || prefs.isEmailNotifications();

        if ((emailOn || mandatory) && user.getEmail() != null) {
            emailService.sendEmailNotification(user.getEmail(), subject, body);
        }
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getUserNotifications(UUID userId) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toNotificationResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public void markAsRead(UUID userId, UUID notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotFoundException("Notification not found: " + notificationId));

        if (!notification.getUserId().equals(userId)) {
            throw new NotFoundException("Notification not found: " + notificationId);
        }

        notification.setRead(true);
        notificationRepository.save(notification);
    }

    @Transactional
    public void markAllAsRead(UUID userId) {
        List<Notification> notifications = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId);
        for (Notification notification : notifications) {
            if (!notification.isRead()) {
                notification.setRead(true);
            }
        }
        notificationRepository.saveAll(notifications);
    }

    @Transactional
    public void deleteNotification(UUID userId, UUID notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotFoundException("Notification not found: " + notificationId));

        if (!notification.getUserId().equals(userId)) {
            throw new NotFoundException("Notification not found: " + notificationId);
        }

        notificationRepository.delete(notification);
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

    private UserPreferences getOrCreatePreferences(UUID userId) {
        return userPreferencesRepository.findByUserId(userId)
                .orElseGet(() -> userPreferencesRepository.save(
                        UserPreferences.builder().userId(userId).build()));
    }

    private UserPreferencesResponse toPreferencesResponse(UserPreferences prefs) {
        return UserPreferencesResponse.builder()
                .emailNotifications(prefs.isEmailNotifications())
                .build();
    }

    private NotificationResponse toNotificationResponse(Notification notification) {
        return NotificationResponse.builder()
                .id(notification.getId())
                .type(notification.getType())
                .title(notification.getTitle())
                .description(notification.getDescription())
                .read(notification.isRead())
                .createdAt(notification.getCreatedAt())
                .build();
    }
}
