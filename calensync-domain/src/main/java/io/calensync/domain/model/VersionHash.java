package io.calensync.domain.model;

import java.util.Objects;

public record VersionHash(String value) {
    public VersionHash {
        Objects.requireNonNull(value, "versionHash must not be null");
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("versionHash must not be blank");
        }
        if (trimmed.contains(":")) {
            throw new IllegalArgumentException("versionHash must not contain ':'");
        }
        value = trimmed;
    }

    public static VersionHash of(String value) {
        return new VersionHash(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
