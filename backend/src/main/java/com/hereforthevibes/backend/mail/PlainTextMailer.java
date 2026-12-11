package com.hereforthevibes.backend.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Sends plain-text email from the app's address. Plain text means nothing a user typed (a
 * name, a subscription's service name) can add HTML or hidden links to a message. Callers
 * keep user-typed text out of subjects, so it can't add mail headers either.
 */
@Component
class PlainTextMailer {
    private final JavaMailSender mailSender;
    private final String from;

    PlainTextMailer(JavaMailSender mailSender, @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    void send(String to, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }
}
