package com.shoppingcart.user.config;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class WebConfig implements WebMvcConfigurer {
    @Value("${cors.origin:}") private String origin;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (origin.isBlank()) return;
        URI uri = URI.create(origin);
        if (uri.getHost() == null || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                || uri.getRawUserInfo() != null || !uri.getRawPath().isEmpty()
                || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalStateException("CORS_ORIGIN debe ser un origen HTTP o HTTPS exacto.");
        }
        registry.addMapping("/v1/user/**").allowedOrigins(origin)
                .allowedMethods("GET", "POST").allowedHeaders("Content-Type", "Authorization");
    }
}
