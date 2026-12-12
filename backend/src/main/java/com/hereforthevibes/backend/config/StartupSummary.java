package com.hereforthevibes.backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Logs one line once the app has started, saying which database and mail server it uses and
 * which optional features are on, so a wrong setting is easy to spot. It never logs keys,
 * passwords or database usernames.
 */
@Component
class StartupSummary {
    private static final Logger log = LoggerFactory.getLogger(StartupSummary.class);
    // host:port and /database from a JDBC URL, skipping any user:password@ part and the ?parameters.
    private static final Pattern JDBC_TARGET = Pattern.compile("//(?:[^/@?]*@)?([^/?]+)(/[^?]*)?");

    private final Environment env;

    StartupSummary(Environment env) {
        this.env = env;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logSummary() {
        log.info("Started with database {}, mail server {}:{}, bank linking {}, AI assistant {}, time zone {}",
                databaseTarget(env.getProperty("spring.datasource.url", "")),
                env.getProperty("spring.mail.host", "(none)"),
                env.getProperty("spring.mail.port", "(default)"),
                isSet("plaid.client-id") && isSet("plaid.secret")
                        ? "on (" + env.getProperty("plaid.env", "sandbox") + ")"
                        : "off (no Plaid keys)",
                isSet("groq.api-key")
                        ? "on (" + env.getProperty("groq.model", "default model") + ")"
                        : "off (no GROQ_API_KEY)",
                env.getProperty("app.time-zone", "(default)"));
    }

    private boolean isSet(String property) {
        String value = env.getProperty(property);
        return value != null && !value.isBlank();
    }

    /** "host:port/database" from a JDBC URL, without credentials or parameters. */
    static String databaseTarget(String url) {
        Matcher matcher = JDBC_TARGET.matcher(url);
        if (!matcher.find()) return "(unrecognized DATABASE_URL)";
        return matcher.group(1) + (matcher.group(2) == null ? "" : matcher.group(2));
    }
}
