package io.calensync.readapi;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Protects {@code /api/v1/admin/**} endpoints with constant-time API key verification.
 * Returns RFC 7807 ProblemDetail (401 Unauthorized) on missing or invalid key.
 */
@Order(4)
public class AdminAuthFilter extends OncePerRequestFilter {

    public static final String ADMIN_KEY_HEADER = "X-Admin-Api-Key";

    private final byte[] expectedKeyBytes;

    public AdminAuthFilter(String expectedApiKey) {
        if (expectedApiKey == null || expectedApiKey.isBlank()) {
            throw new IllegalArgumentException("admin API key must not be blank");
        }
        this.expectedKeyBytes = expectedApiKey.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        return !uri.startsWith("/api/v1/admin/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String provided = request.getHeader(ADMIN_KEY_HEADER);
        boolean valid = provided != null && MessageDigest.isEqual(
                expectedKeyBytes,
                provided.getBytes(StandardCharsets.UTF_8)
        );
        if (!valid) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("""
                    {"type":"https://calensync.io/problems/unauthorized","title":"Unauthorized","status":401,"detail":"Valid X-Admin-Api-Key header is required for admin endpoints."}""");
            return;
        }
        filterChain.doFilter(request, response);
    }
}
