package io.calensync.readapi;

import io.calensync.domain.model.TenantId;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Enforces per-tenant token-bucket rate limiting on /api/v1/** and /mcp/** endpoints.
 * Responds with HTTP 429 Too Many Requests using RFC 7807 ProblemDetail JSON.
 */
@Order(3)
public class RateLimitFilter extends OncePerRequestFilter {

    private final TenantRateLimiter rateLimiter;
    private final TenantHeaderResolver tenantResolver;

    public RateLimitFilter(TenantRateLimiter rateLimiter, TenantHeaderResolver tenantResolver) {
        this.rateLimiter = rateLimiter;
        this.tenantResolver = tenantResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        if (uri.contains(";") || uri.contains("//") || uri.contains("..")) {
            return false; // Always filter suspicious URIs
        }
        return !uri.startsWith("/api/v1/") && !uri.startsWith("/mcp/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String uri = request.getRequestURI();
        if (uri.contains(";") || uri.contains("//") || uri.contains("..")) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("""
                    {"type":"https://calensync.io/problems/invalid-path","title":"Invalid Request Path","status":400,"detail":"Path matrix parameters and traversal sequences are not allowed."}""");
            return;
        }
        TenantId tenant;
        try {
            tenant = tenantResolver.resolve(request);
        } catch (IllegalArgumentException ex) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("""
                    {"type":"https://calensync.io/problems/invalid-tenant","title":"Invalid Tenant Header","status":400,"detail":"%s"}"""
                    .formatted(ex.getMessage().replace("\"", "\\\"")));
            return;
        }
        if (!rateLimiter.tryConsume(tenant)) {
            long retryAfter = rateLimiter.retryAfterSeconds();
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter));
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("""
                    {"type":"https://calensync.io/problems/rate-limit-exceeded","title":"Rate Limit Exceeded","status":429,"detail":"Too many requests for tenant %s. Retry after %ds."}"""
                    .formatted(tenant.value(), retryAfter));
            return;
        }
        filterChain.doFilter(request, response);
    }
}
