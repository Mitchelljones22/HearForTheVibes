package com.hereforthevibes.backend.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Writes account emails: password reset and email change. Links always start with the
 * configured app.base-url and never with anything taken from the request, so an attacker
 * can't make the email point at their own site.
 */
@Component
public class AccountMailer {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);

    private final PlainTextMailer mailer;
    private final String baseUrl;

    AccountMailer(PlainTextMailer mailer, @Value("${app.base-url}") String baseUrl) {
        this.mailer = mailer;
        this.baseUrl = baseUrl;
    }

    public void sendPasswordResetLink(String to, String firstName, String token, Duration validFor) {
        mailer.send(to, "Reset your Subscription Tracker password", """
                Hi %s,

                We received a request to reset the password for your Subscription Tracker account.
                Use this link to choose a new password. It works once and expires in %d minutes:

                %s

                If you didn't ask for this, you can ignore this email. Your password won't change.
                """.formatted(firstName, validFor.toMinutes(), link("/resetpassword", token)));
    }

    public void sendPasswordChangedNotice(String to, String firstName) {
        mailer.send(to, "Your Subscription Tracker password was changed", """
                Hi %s,

                The password for your Subscription Tracker account was just changed, and every other
                device signed in to your account was signed out.

                If this wasn't you, reset your password right away from the sign-in page
                and contact support.
                """.formatted(firstName));
    }

    /**
     * Sent to the address the account had, once it has been deleted. createdOn is null for
     * accounts made before the creation date was recorded.
     */
    public void sendAccountDeletedNotice(String to, String firstName, LocalDate createdOn, LocalDate deletedOn) {
        mailer.send(to, "Your Subscription Tracker account was deleted", """
                Hi %s,

                Thank you for using Subscription Tracker to keep track of your subscriptions.

                Your account has been deleted, along with your tracked subscriptions, linked
                banks and notification settings. You won't get any more emails from us.

                Account life: %s - %s

                If you didn't delete your account, contact support right away.
                """.formatted(firstName, createdOn == null ? "unknown" : DATE.format(createdOn), DATE.format(deletedOn)));
    }

    /** Sent to the new address: the change only happens once this link is opened. */
    public void sendEmailChangeLink(String to, String firstName, String token, Duration validFor) {
        mailer.send(to, "Confirm your new Subscription Tracker email", """
                Hi %s,

                Someone asked to use this address for a Subscription Tracker account. To confirm it,
                open this link. It works once and expires in %d minutes:

                %s

                Until you do, the account keeps its current email. If you didn't ask for this,
                you can ignore this email.
                """.formatted(firstName, validFor.toMinutes(), link("/confirm-email", token)));
    }

    /** Sent to the current address when a change is requested, so the owner can react before it's confirmed. */
    public void sendEmailChangeRequestedNotice(String to, String firstName, String newEmail) {
        mailer.send(to, "An email change was requested for your Subscription Tracker account", """
                Hi %s,

                Someone signed in to your Subscription Tracker account asked to change its email to:

                %s

                Nothing changes until that address confirms it. If this wasn't you, change your
                password right away from the profile page, which signs out every other device.
                """.formatted(firstName, newEmail));
    }

    /** Sent to the old address after the change is confirmed. */
    public void sendEmailChangedNotice(String to, String firstName, String newEmail) {
        mailer.send(to, "Your Subscription Tracker email was changed", """
                Hi %s,

                Your Subscription Tracker account now uses this email address:

                %s

                Emails, including password reset links, will go there from now on. If this
                wasn't you, contact support right away.
                """.formatted(firstName, newEmail));
    }

    private String link(String path, String token) {
        return UriComponentsBuilder.fromUriString(baseUrl)
                .path(path)
                .queryParam("token", token)
                .build()
                .toUriString();
    }
}
