package com.hereforthevibes.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on @Async (emails are sent in the background, so a reset request answers just as
 * fast for registered and unregistered emails) and @Scheduled (cleanup jobs).
 */
@Configuration
@EnableAsync
@EnableScheduling
class AsyncConfig {
}
