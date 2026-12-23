package io.calensync.domain.model;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

public record TenantId(String value) {
    private static final Pattern VALID_TENANT = Pattern.compile("^[a-z0-9._-]{1,64}$");

    public TenantId {
        Objects.requireNonNull(value, "tenantId must not be null");
        String trimmed = value.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("tenantId must not be blank");
        }
        if (trimmed.contains(":")) {
            throw new IllegalArgumentException("tenantId must not contain ':'");
        }
        if (!VALID_TENANT.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("tenantId must match [a-z0-9._-]{1,64}");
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
