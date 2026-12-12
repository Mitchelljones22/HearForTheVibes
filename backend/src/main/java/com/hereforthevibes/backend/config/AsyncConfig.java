package com.hereforthevibes.backend.config;

import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.Map;

/**
 * Turns on @Async (emails are sent in the background, so a reset request answers just as
 * fast for registered and unregistered emails) and @Scheduled (cleanup jobs).
 */
@Configuration
@EnableAsync
@EnableScheduling
class AsyncConfig {

    /**
     * Background tasks keep the logging context (request ID and user ID, see RequestIdFilter)
     * of the request that started them, so an email sent in the background logs under the
     * same request ID.
     */
    @Bean
    TaskDecorator logContextTaskDecorator() {
        return task -> {
            Map<String, String> context = MDC.getCopyOfContextMap();
            return () -> {
                Map<String, String> previous = MDC.getCopyOfContextMap();
                if (context == null) MDC.clear(); else MDC.setContextMap(context);
                try {
                    task.run();
                } finally {
                    if (previous == null) MDC.clear(); else MDC.setContextMap(previous);
                }
            };
        };
    }
}
