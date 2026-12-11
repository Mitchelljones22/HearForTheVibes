package com.hereforthevibes.backend.common;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * The app's calendar. Renewal dates are plain dates (no time zone), so "today" has to be
 * decided in one configured zone (app.time-zone) instead of the server's, which is UTC in
 * Docker and would make reminders go out a day early in the evening.
 */
@Component
public class AppTime {
    private final Clock clock;

    @Autowired
    public AppTime(@Value("${app.time-zone:America/Chicago}") String zone) {
        this(Clock.system(ZoneId.of(zone)));
    }

    /** For tests, to fix the date. */
    public AppTime(Clock clock) {
        this.clock = clock;
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    /** The calendar date of a moment, or null when there is none. */
    public LocalDate dateOf(Instant instant) {
        return instant == null ? null : LocalDate.ofInstant(instant, clock.getZone());
    }

    public ZoneId zone() {
        return clock.getZone();
    }
}
