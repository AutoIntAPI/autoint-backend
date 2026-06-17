package io.autoint.service.email;

public record OutboundEmail(
        String to,
        String from,
        String subject,
        String html) {

    public static OutboundEmail html(String to, String from, String subject, String html) {
        return new OutboundEmail(to, from, subject, html);
    }
}
