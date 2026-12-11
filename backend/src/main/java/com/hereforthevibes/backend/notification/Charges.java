package com.hereforthevibes.backend.notification;

import com.hereforthevibes.backend.mail.NotificationMailer;
import com.hereforthevibes.backend.subscription.Subscription;

import java.util.Locale;

final class Charges {
    private Charges() {
    }

    static NotificationMailer.Charge of(Subscription s) {
        return new NotificationMailer.Charge(s.getServiceName(), s.getCost(),
                s.getBillingCycle().name().toLowerCase(Locale.ROOT), s.getNextRenewalDate());
    }
}
