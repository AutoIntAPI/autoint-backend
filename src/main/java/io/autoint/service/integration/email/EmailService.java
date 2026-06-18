package io.autoint.service.integration.email;

import java.util.Set;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import io.autoint.config.MailProperties;
import io.autoint.enums.UserRoleName;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final ResendEmailClient resendEmailClient;
    private final MailProperties mailProperties;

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
        String html = """
                <div style="font-family:sans-serif;max-width:480px;margin:auto;padding:32px">
                  <h2 style="margin-bottom:8px">Verify your email</h2>
                  <p style="color:#555;margin-bottom:24px">Click the button below to verify your AutoInt email address. This link expires in 24 hours.</p>
                  <a href="%s"
                     style="display:inline-block;padding:12px 24px;background:#1a73e8;color:#fff;text-decoration:none;border-radius:6px;font-weight:600">
                    Verify Email
                  </a>
                  <p style="color:#999;font-size:12px;margin-top:24px">If you didn't request this, you can safely ignore this email.</p>
                </div>
                """
                .formatted(verificationLink);
        sendHtmlMessage(toEmail, "Verify your AutoInt email", html);
    }

    @Async
    public void sendWelcomeEmail(String toEmail, String displayName) {
        sendSimpleMessage(toEmail, "Welcome to AutoInt", "Welcome " + displayName + ", your account is ready.");
    }

    @Async
    public void sendTestEmail(String toEmail) {
        sendSimpleMessage(toEmail, "AutoInt — Email Integration Test",
                "This is a test message from AutoInt to confirm your email integration is working correctly.");
    }

    // ── PR / notification emails ──────────────────────────────────────────────

    /**
     * Generic notification email used by
     * {@code NotificationService#sendNotification}.
     * The subject and body are composed by the event listener for each event type.
     */
    @Async
    public void sendNotificationEmail(String toEmail, String subject, String body) {
        sendSimpleMessage(toEmail, subject, body);
    }

    private void sendHtmlMessage(String toEmail, String subject, String html) {
        resendEmailClient.send(OutboundEmail.html(toEmail, buildFrom(), subject, html));
    }

    private void sendSimpleMessage(String toEmail, String subject, String text) {
        sendHtmlMessage(toEmail, subject, toBasicHtml(subject, text));
    }

    private String buildFrom() {
        String fromName = mailProperties.getFromName();
        String fromEmail = mailProperties.getFromEmail();
        if (fromName == null || fromName.isBlank()) {
            return fromEmail;
        }
        return fromName.trim() + " <" + fromEmail.trim() + ">";
    }

    private String toBasicHtml(String subject, String text) {
        String safeSubject = escapeHtml(subject);
        String safeText = escapeHtml(text).replace("\n", "<br/>");
        return """
                <div style="font-family:sans-serif;max-width:480px;margin:auto;padding:32px">
                  <h2 style="margin-bottom:12px">%s</h2>
                  <p style="color:#444;line-height:1.6;margin:0">%s</p>
                </div>
                """.formatted(safeSubject, safeText);
    }

    private String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
