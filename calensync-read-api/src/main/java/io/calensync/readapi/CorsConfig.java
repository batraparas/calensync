package io.calensync.readapi;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configurable CORS support allowing the optional, standalone calensync-ui frontend
 * to call the API from a separate origin/port.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final String[] allowedOrigins;

    public CorsConfig(
            @Value("${calensync.cors.allowed-origins:http://localhost:3000,http://localhost:5173,http://127.0.0.1:5500}") String allowedOriginsCsv
    ) {
        this.allowedOrigins = java.util.Arrays.stream(allowedOriginsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "OPTIONS")
                .allowedHeaders("Content-Type", "X-Tenant-Id", "X-Admin-Api-Key", "X-CalenSync-Signature", "If-None-Match", "X-Correlation-Id")
                .exposedHeaders("ETag", "X-Correlation-Id", "Retry-After");
    }
}
