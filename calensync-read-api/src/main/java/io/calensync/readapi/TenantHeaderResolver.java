package io.calensync.readapi;

import io.calensync.domain.model.TenantId;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * Resolves the caller's tenant from request context.
 * Phase 3 swaps this implementation to extract strictly from OAuth2 JWT claims.
 */
@Component
public class TenantHeaderResolver {

    public static final String TENANT_HEADER = "X-Tenant-Id";

    public TenantId resolve(HttpServletRequest request) {
        String header = request.getHeader(TENANT_HEADER);
        if (header == null || header.isBlank()) {
            return TenantId.of("default");
        }
        return TenantId.of(header);
    }
}
