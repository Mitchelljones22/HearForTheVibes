package com.hereforthevibes.backend.common;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Allows up to maxRequests per key in any sliding window, at least minInterval apart.
 * Counts live in memory, so they reset when the app restarts and aren't shared between
 * servers. That is enough for one local server; a deployment with several servers would
 * keep them in shared storage instead.
 */
public final class RateLimiter {
    private final int maxRequests;
    private final Duration window;
    private final Duration minInterval;
    private final Clock clock;
    // Each key's recent request times, oldest first. Only changed inside compute(),
    // which locks that key, so concurrent requests for one key are counted correctly.
    private final Map<String, Deque<Instant>> recentRequests = new ConcurrentHashMap<>();

    public RateLimiter(int maxRequests, Duration window, Duration minInterval, Clock clock) {
        this.maxRequests = maxRequests;
        this.window = window;
        this.minInterval = minInterval;
        this.clock = clock;
    }

    /** Records the request and returns true when the key is under its limit. */
    public boolean tryAcquire(String key) {
        Instant now = clock.instant();
        boolean[] allowed = {false};
        recentRequests.compute(key, (k, times) -> {
            Deque<Instant> history = times == null ? new ArrayDeque<>() : times;
            dropExpired(history, now);
            Instant last = history.peekLast();
            boolean spacedOut = last == null || !now.isBefore(last.plus(minInterval));
            if (history.size() < maxRequests && spacedOut) {
                history.addLast(now);
                allowed[0] = true;
            }
            return history.isEmpty() ? null : history;
        });
        return allowed[0];
    }

    /** Forgets keys with no requests left in the window, so memory doesn't keep growing. */
    public void purgeExpired() {
        Instant now = clock.instant();
        for (String key : recentRequests.keySet()) {
            recentRequests.computeIfPresent(key, (k, history) -> {
                dropExpired(history, now);
                return history.isEmpty() ? null : history;
            });
        }
    }

    public void clear() {
        recentRequests.clear();
    }

    private void dropExpired(Deque<Instant> history, Instant now) {
        Instant windowStart = now.minus(window);
        while (!history.isEmpty() && !history.peekFirst().isAfter(windowStart)) {
            history.removeFirst();
        }
    }
}
