package io.calensync.infrastructure.persistence;

import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.CutOffRule;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.DayType;
import io.calensync.domain.model.HolidayEntry;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.VersionHash;
import io.calensync.domain.port.CalendarRevisionRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * PostgreSQL JDBC adapter implementing {@link CalendarRevisionRepository}
 * over Flyway-managed immutable snapshot tables ({@code dataset_revisions} and {@code calendar_entries}).
 */
public class JdbcCalendarRevisionRepository implements CalendarRevisionRepository {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public JdbcCalendarRevisionRepository(JdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc must not be null");
        this.tx = new TransactionTemplate(new DataSourceTransactionManager(Objects.requireNonNull(jdbc.getDataSource(), "dataSource must not be null")));
    }

    @Override
    public CalendarRevision save(CalendarRevision revision) {
        return tx.execute(status -> saveTransactional(revision));
    }

    private CalendarRevision saveTransactional(CalendarRevision revision) {
        String weekendCsv = revision.weekendDays().stream()
                .map(DayOfWeek::name)
                .sorted()
                .collect(Collectors.joining(","));

        String payloadSha = sha256Hex(revision.tenantId() + "|" + revision.datasetKey() + "|" + revision.versionHash() + "|" + revision.specialDays().size());

        Long revisionId = jdbc.queryForObject("""
                INSERT INTO dataset_revisions (
                    tenant_id, dataset_key, version_hash, effective_from, effective_to,
                    etag, payload_sha256, status, zone_id, standard_cut_off, default_half_day_cut_off, weekend_days
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?, ?)
                ON CONFLICT (tenant_id, dataset_key, version_hash) DO UPDATE
                    SET effective_from = EXCLUDED.effective_from,
                        effective_to = EXCLUDED.effective_to,
                        etag = EXCLUDED.etag,
                        payload_sha256 = EXCLUDED.payload_sha256,
                        zone_id = EXCLUDED.zone_id,
                        standard_cut_off = EXCLUDED.standard_cut_off,
                        default_half_day_cut_off = EXCLUDED.default_half_day_cut_off,
                        weekend_days = EXCLUDED.weekend_days
                RETURNING id
                """,
                Long.class,
                revision.tenantId().value(),
                revision.datasetKey().value(),
                revision.versionHash().value(),
                Timestamp.from(revision.effectiveFrom()),
                revision.effectiveTo() != null ? Timestamp.from(revision.effectiveTo()) : null,
                revision.etag(),
                payloadSha,
                revision.cutOffRule().zoneId().getId(),
                Time.valueOf(revision.cutOffRule().standardCutOff()),
                revision.cutOffRule().defaultHalfDayCutOff() != null ? Time.valueOf(revision.cutOffRule().defaultHalfDayCutOff()) : null,
                weekendCsv
        );

        jdbc.update("DELETE FROM calendar_entries WHERE revision_id = ?", revisionId);
        List<HolidayEntry> entries = List.copyOf(revision.specialDays().values());
        jdbc.batchUpdate("""
                INSERT INTO calendar_entries (revision_id, entry_date, day_type, entry_name, early_cut_off)
                VALUES (?, ?, ?, ?, ?)
                """,
                entries,
                200,
                (ps, entry) -> {
                    ps.setLong(1, revisionId);
                    ps.setDate(2, java.sql.Date.valueOf(entry.date()));
                    ps.setString(3, entry.dayType().name());
                    ps.setString(4, entry.name().length() > 128 ? entry.name().substring(0, 128) : entry.name());
                    if (entry.earlyCutOff() != null) {
                        ps.setTime(5, Time.valueOf(entry.earlyCutOff()));
                    } else {
                        ps.setNull(5, java.sql.Types.TIME);
                    }
                }
        );
        return revision;
    }

    @Override
    public Optional<CalendarRevision> findActive(TenantId tenantId, DatasetKey datasetKey) {
        List<RevisionRow> rows = jdbc.query("""
                SELECT * FROM dataset_revisions
                WHERE tenant_id = ? AND dataset_key = ? AND status = 'ACTIVE'
                ORDER BY effective_from DESC, id DESC
                LIMIT 1
                """,
                this::mapRevisionRow,
                tenantId.value(),
                datasetKey.value()
        );
        return rows.stream().findFirst().map(this::hydrateEntries);
    }

    @Override
    public Optional<CalendarRevision> findAsOf(TenantId tenantId, DatasetKey datasetKey, Instant asOf) {
        List<RevisionRow> rows = jdbc.query("""
                SELECT * FROM dataset_revisions
                WHERE tenant_id = ? AND dataset_key = ? AND status = 'ACTIVE'
                  AND effective_from <= ?
                  AND (effective_to IS NULL OR effective_to > ?)
                ORDER BY effective_from DESC, id DESC
                LIMIT 1
                """,
                this::mapRevisionRow,
                tenantId.value(),
                datasetKey.value(),
                Timestamp.from(asOf),
                Timestamp.from(asOf)
        );
        return rows.stream().findFirst().map(this::hydrateEntries);
    }

    @Override
    public Optional<CalendarRevision> findByVersion(TenantId tenantId, DatasetKey datasetKey, VersionHash versionHash) {
        List<RevisionRow> rows = jdbc.query("""
                SELECT * FROM dataset_revisions
                WHERE tenant_id = ? AND dataset_key = ? AND version_hash = ?
                LIMIT 1
                """,
                this::mapRevisionRow,
                tenantId.value(),
                datasetKey.value(),
                versionHash.value()
        );
        return rows.stream().findFirst().map(this::hydrateEntries);
    }

    private record RevisionRow(long id, CalendarRevision withoutEntries) {
    }

    private RevisionRow mapRevisionRow(ResultSet rs, int rowNum) throws SQLException {
        long id = rs.getLong("id");
        Timestamp effFrom = rs.getTimestamp("effective_from");
        Timestamp effTo = rs.getTimestamp("effective_to");
        Time stdCut = rs.getTime("standard_cut_off");
        Time halfCut = rs.getTime("default_half_day_cut_off");
        String weekendCsv = rs.getString("weekend_days");

        Set<DayOfWeek> weekends = weekendCsv == null || weekendCsv.isBlank()
                ? Set.of()
                : Arrays.stream(weekendCsv.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .map(DayOfWeek::valueOf)
                        .collect(Collectors.toUnmodifiableSet());

        CalendarRevision rev = new CalendarRevision(
                TenantId.of(rs.getString("tenant_id")),
                DatasetKey.of(rs.getString("dataset_key")),
                VersionHash.of(rs.getString("version_hash")),
                effFrom.toInstant(),
                effTo != null ? effTo.toInstant() : null,
                weekends,
                new CutOffRule(
                        ZoneId.of(rs.getString("zone_id")),
                        stdCut.toLocalTime(),
                        halfCut != null ? halfCut.toLocalTime() : null
                ),
                Map.of(),
                rs.getString("etag")
        );
        return new RevisionRow(id, rev);
    }

    private CalendarRevision hydrateEntries(RevisionRow row) {
        List<HolidayEntry> entries = jdbc.query("""
                SELECT entry_date, day_type, entry_name, early_cut_off
                FROM calendar_entries
                WHERE revision_id = ?
                ORDER BY entry_date ASC
                """,
                (rs, rowNum) -> {
                    LocalDate date = rs.getDate("entry_date").toLocalDate();
                    DayType dayType = DayType.valueOf(rs.getString("day_type"));
                    String name = rs.getString("entry_name");
                    Time early = rs.getTime("early_cut_off");
                    LocalTime earlyTime = early != null ? early.toLocalTime() : null;
                    return new HolidayEntry(date, name, dayType, earlyTime);
                },
                row.id()
        );

        Map<LocalDate, HolidayEntry> map = new LinkedHashMap<>();
        for (HolidayEntry e : entries) {
            map.put(e.date(), e);
        }
        CalendarRevision base = row.withoutEntries();
        return new CalendarRevision(
                base.tenantId(),
                base.datasetKey(),
                base.versionHash(),
                base.effectiveFrom(),
                base.effectiveTo(),
                base.weekendDays(),
                base.cutOffRule(),
                map,
                base.etag()
        );
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
