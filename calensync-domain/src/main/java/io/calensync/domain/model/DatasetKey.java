package io.calensync.domain.model;

import java.util.Locale;
import java.util.Objects;

public record DatasetKey(String value) {
    public DatasetKey {
        Objects.requireNonNull(value, "datasetKey must not be null");
        String trimmed = value.trim().toUpperCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("datasetKey must not be blank");
        }
        if (trimmed.contains(":")) {
            throw new IllegalArgumentException("datasetKey must not contain ':'");
        }
        value = trimmed;
    }

    public static DatasetKey of(String value) {
        return new DatasetKey(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
