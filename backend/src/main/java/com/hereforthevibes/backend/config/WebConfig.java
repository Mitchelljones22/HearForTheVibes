package com.hereforthevibes.backend.config;

import com.hereforthevibes.backend.auth.SessionValidationInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class WebConfig implements WebMvcConfigurer {
    private final SessionValidationInterceptor sessionValidationInterceptor;
    private final NoStoreInterceptor noStoreInterceptor;

    WebConfig(SessionValidationInterceptor sessionValidationInterceptor, NoStoreInterceptor noStoreInterceptor) {
        this.sessionValidationInterceptor = sessionValidationInterceptor;
        this.noStoreInterceptor = noStoreInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(noStoreInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(sessionValidationInterceptor).addPathPatterns("/api/**");
    }
}
