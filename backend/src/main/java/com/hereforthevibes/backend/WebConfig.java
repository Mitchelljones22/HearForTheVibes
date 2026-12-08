package com.hereforthevibes.backend;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class WebConfig implements WebMvcConfigurer {
    private final SessionValidationInterceptor sessionValidationInterceptor;

    WebConfig(SessionValidationInterceptor sessionValidationInterceptor) {
        this.sessionValidationInterceptor = sessionValidationInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(sessionValidationInterceptor).addPathPatterns("/api/**");
    }
}
