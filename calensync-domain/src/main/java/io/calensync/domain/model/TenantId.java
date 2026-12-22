package io.calensync.domain.model;

import java.util.Locale;
import java.util.Objects;

public record TenantId(String value) {
    public TenantId {
        Objects.requireNonNull(value, "tenantId must not be null");
        String trimmed = value.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("tenantId must not be blank");
        }
        if (trimmed.contains(":")) {
            throw new IllegalArgumentException("tenantId must not contain ':'");
        }
        value = trimmed;
    }

    public static TenantId of(String value) {
        return new TenantId(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
