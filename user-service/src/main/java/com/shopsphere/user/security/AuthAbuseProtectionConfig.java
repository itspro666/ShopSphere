package com.shopsphere.user.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AuthAbuseProtectionConfig implements WebMvcConfigurer {
    private final AuthAbuseProtectionInterceptor interceptor;

    public AuthAbuseProtectionConfig(AuthAbuseProtectionInterceptor interceptor) {
        this.interceptor = interceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor).addPathPatterns("/api/auth/**");
    }
}
