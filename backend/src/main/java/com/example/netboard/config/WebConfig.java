package com.example.netboard.config;

import com.example.netboard.security.AdminInterceptor;
import com.example.netboard.security.AuthInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AppProperties properties;
    private final AuthInterceptor authInterceptor;
    private final AdminInterceptor adminInterceptor;

    public WebConfig(AppProperties properties, AuthInterceptor authInterceptor,
                     AdminInterceptor adminInterceptor) {
        this.properties = properties;
        this.authInterceptor = authInterceptor;
        this.adminInterceptor = adminInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .order(0)
                .addPathPatterns("/api/tasks/**", "/api/activity", "/api/activity/**",
                        "/api/presence", "/api/presence/**", "/api/auth/me", "/api/auth/logout",
                        "/api/profile", "/api/profile/**", "/api/admin/**");
        registry.addInterceptor(adminInterceptor)
                .order(1)
                .addPathPatterns("/api/admin/**");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(properties.getAllowedOrigins().toArray(String[]::new))
                .allowedMethods("GET", "POST", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type")
                .exposedHeaders("Location")
                .maxAge(3600);
    }
}