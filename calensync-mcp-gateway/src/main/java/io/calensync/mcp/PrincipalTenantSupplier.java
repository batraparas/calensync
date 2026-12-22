package io.calensync.mcp;

import io.calensync.domain.model.TenantId;

/**
 * Principal-aware context supplying the authenticated tenant ID.
 * Tenant identity MUST originate from the authenticated security context—never from AI prompt arguments.
 */
@FunctionalInterface
public interface PrincipalTenantSupplier {
    TenantId currentTenant();
}
