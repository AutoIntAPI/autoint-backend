package io.autoint.service.integration.email;

public record OutboundEmail(
        String to,
        String from,
        String subject,
        String html) {

    public static OutboundEmail html(String to, String from, String subject, String html) {
        return new OutboundEmail(to, from, subject, html);
    }
}
