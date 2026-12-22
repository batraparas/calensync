package io.calensync.domain.model;

import java.util.List;
import java.util.Objects;

public record CalendarDiff(
        VersionHash fromVersion,
        VersionHash toVersion,
        List<HolidayEntry> added,
        List<HolidayEntry> removed,
        List<HolidayEntry> modified
) {
    public CalendarDiff {
        Objects.requireNonNull(fromVersion, "fromVersion must not be null");
        Objects.requireNonNull(toVersion, "toVersion must not be null");
        Objects.requireNonNull(added, "added must not be null");
        Objects.requireNonNull(removed, "removed must not be null");
        Objects.requireNonNull(modified, "modified must not be null");
        added = List.copyOf(added);
        removed = List.copyOf(removed);
        modified = List.copyOf(modified);
    }

    public boolean isEmpty() {
        return added.isEmpty() && removed.isEmpty() && modified.isEmpty();
    }
}
