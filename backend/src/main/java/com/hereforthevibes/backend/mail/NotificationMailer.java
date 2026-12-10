package com.hereforthevibes.backend.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Writes the emails a user turns on under Notifications: renewal reminders and the weekly summary. */
@Component
public class NotificationMailer {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US);

    private final PlainTextMailer mailer;
    private final String settingsLink;

    NotificationMailer(PlainTextMailer mailer, @Value("${app.base-url}") String baseUrl) {
        this.mailer = mailer;
        this.settingsLink = UriComponentsBuilder.fromUriString(baseUrl).path("/profile").fragment("notifications")
                .build().toUriString();
    }

    /** One subscription charge, as it appears in an email. */
    public record Charge(String serviceName, BigDecimal cost, String billingCycle, LocalDate date) {
    }

    public void sendRenewalReminder(String to, String firstName, Charge charge) {
        mailer.send(to, "A subscription renews soon", """
                Hi %s,

                %s renews on %s for %s (%s).

                If you don't want to keep it, cancel it with the provider before then.

                %s
                """.formatted(firstName, charge.serviceName(), DATE.format(charge.date()), money(charge.cost()),
                charge.billingCycle(), footer()));
    }

    public void sendWeeklySummary(String to, String firstName, int activeCount, BigDecimal monthlyTotal,
                                  List<Charge> comingUp) {
        String upcoming = comingUp.isEmpty()
                ? "Nothing renews in the next 7 days."
                : comingUp.stream()
                        .map(c -> "  - %s: %s on %s".formatted(c.serviceName(), money(c.cost()), DATE.format(c.date())))
                        .collect(Collectors.joining("\n", "Renewing in the next 7 days:\n", ""));
        mailer.send(to, "Your weekly subscription summary", """
                Hi %s,

                You're tracking %d active subscription%s, about %s a month.

                %s

                %s
                """.formatted(firstName, activeCount, activeCount == 1 ? "" : "s", money(monthlyTotal),
                upcoming, footer()));
    }

    private String footer() {
        return "Change which emails you get: " + settingsLink;
    }

    private static String money(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.US).format(amount);
    }
}
