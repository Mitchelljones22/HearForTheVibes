package com.hereforthevibes.backend.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Duration;

/**
 * Writes and sends account emails. They are plain text, so nothing a user typed (such as
 * their name) can add HTML or links to the message. Links always start with the configured
 * app.base-url and never with anything taken from the request, so an attacker can't make
 * the email point at their own site.
 */
@Component
public class AccountMailer {
    private final JavaMailSender mailSender;
    private final String from;
    private final String baseUrl;

    public AccountMailer(JavaMailSender mailSender,
                  @Value("${app.mail.from}") String from,
                  @Value("${app.base-url}") String baseUrl) {
        this.mailSender = mailSender;
        this.from = from;
        this.baseUrl = baseUrl;
    }

    public void sendPasswordResetLink(String to, String firstName, String token, Duration validFor) {
        String link = UriComponentsBuilder.fromUriString(baseUrl)
                .path("/resetpassword")
                .queryParam("token", token)
                .build()
                .toUriString();
        send(to, "Reset your HearForTheVibes password", """
                Hi %s,

                We received a request to reset the password for your HearForTheVibes account.
                Use this link to choose a new password. It works once and expires in %d minutes:

                %s

                If you didn't ask for this, you can ignore this email. Your password won't change.
                """.formatted(firstName, validFor.toMinutes(), link));
    }

    public void sendPasswordChangedNotice(String to, String firstName) {
        send(to, "Your HearForTheVibes password was changed", """
                Hi %s,

                The password for your HearForTheVibes account was just changed, and every other
                device signed in to your account was signed out.

                If this wasn't you, reset your password right away from the sign-in page
                and contact support.
                """.formatted(firstName));
    }

    private void send(String to, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }
}
