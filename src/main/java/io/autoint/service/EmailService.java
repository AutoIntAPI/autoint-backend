package io.autoint.service;

import io.autoint.enums.UserRoleName;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final JavaMailSender javaMailSender;

    @Async
    public void sendInvitationEmail(String toEmail, String invitationLink, String customMessage) {
        String body = "You were invited to AutoInt. Use this link: " + invitationLink
            + (customMessage == null || customMessage.isBlank() ? "" : "\n\nMessage: " + customMessage);
        sendSimpleMessage(toEmail, "AutoInt Invitation", body);
    }

    // review with auth module - may not be needed
    @Async
    public void sendRoleChangedEmail(String toEmail, Set<UserRoleName> newRoles) {
        sendSimpleMessage(toEmail, "Roles Updated", "Your roles were changed to " + newRoles + ".");
    }

    @Async
    public void sendAccountDeactivatedEmail(String toEmail) {
        sendSimpleMessage(toEmail, "Account Deactivated", "Your account was deactivated.");
    }

    @Async
    public void sendAccountReactivatedEmail(String toEmail) {
        sendSimpleMessage(toEmail, "Account Reactivated", "Your account was reactivated.");
    }

    @Async
    public void sendEmailVerificationEmail(String toEmail, String verificationLink) {
        sendSimpleMessage(toEmail, "Verify your AutoInt email",
                "Please verify your email address by clicking the link below:\n\n" + verificationLink
                        + "\n\nThis link expires in 24 hours.");
    }

    @Async
    public void sendWelcomeEmail(String toEmail, String firstName) {
        sendSimpleMessage(toEmail, "Welcome to AutoInt", "Welcome " + firstName + ", your account is ready.");
    }

    @Async
    public void sendTestEmail(String toEmail) {
        sendSimpleMessage(toEmail, "AutoInt — Email Integration Test",
                "This is a test message from AutoInt to confirm your email integration is working correctly.");
    }

    // ── PR / notification emails ──────────────────────────────────────────────

    /**
     * Generic notification email used by {@code NotificationService#sendNotification}.
     * The subject and body are composed by the event listener for each event type.
     */
    @Async
    public void sendNotificationEmail(String toEmail, String subject, String body) {
        sendSimpleMessage(toEmail, subject, body);
    }

    private void sendSimpleMessage(String toEmail, String subject, String text) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(toEmail);
            message.setSubject(subject);
            message.setText(text);
            javaMailSender.send(message);
        } catch (MailException ex) {
            log.warn("Email send failed to {} with subject {}", toEmail, subject, ex);
        }
    }
}
