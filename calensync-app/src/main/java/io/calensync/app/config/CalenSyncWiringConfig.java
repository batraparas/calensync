package io.calensync.app.config;

import io.calensync.application.CalendarQueryService;
import io.calensync.domain.engine.CalendarEngine;
import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.CutOffRule;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.HolidayEntry;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.VersionHash;
import io.calensync.domain.port.CalendarCachePort;
import io.calensync.domain.port.CalendarRevisionRepository;
import io.calensync.domain.port.EventPublisherPort;
import io.calensync.infrastructure.cache.CaffeineCalendarCacheAdapter;
import io.calensync.infrastructure.cache.RedisCalendarCacheAdapter;
import io.calensync.infrastructure.cache.TieredCalendarCacheAdapter;
import io.calensync.infrastructure.events.LoggingEventPublisherAdapter;
import io.calensync.infrastructure.persistence.InMemoryCalendarRevisionRepository;
import io.calensync.infrastructure.persistence.JdbcCalendarRevisionRepository;
import io.calensync.ingestion.CountrySyncService;
import io.calensync.ingestion.DeadLetterQueuePort;
import io.calensync.ingestion.DeltaSyncService;
import io.calensync.ingestion.InMemoryDeadLetterQueue;
import io.calensync.ingestion.InMemoryIngestionLock;
import io.calensync.ingestion.IngestionLockPort;
import io.calensync.mcp.CalenSyncMcpTools;
import io.calensync.mcp.PrincipalTenantSupplier;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import io.calensync.readapi.AdminAuthFilter;
import io.calensync.readapi.RateLimitFilter;
import io.calensync.readapi.TenantHeaderResolver;
import io.calensync.readapi.TenantRateLimiter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;

@Configuration
public class CalenSyncWiringConfig {

    @Bean
    public CalendarEngine calendarEngine() {
        return new CalendarEngine();
    }

    @Bean
    @Profile("!docker & !prod")
    public CalendarRevisionRepository inMemoryCalendarRevisionRepository() {
        return new InMemoryCalendarRevisionRepository();
    }

    @Bean
    @Profile({"docker", "prod"})
    public CalendarRevisionRepository jdbcCalendarRevisionRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcCalendarRevisionRepository(jdbcTemplate);
    }

    @Bean
    public CaffeineCalendarCacheAdapter l1CaffeineCacheAdapter(
            @Value("${calensync.cache.l1.max-size:10000}") long maxSize,
            @Value("${calensync.cache.l1.ttl-seconds:300}") long ttlSeconds
    ) {
        return new CaffeineCalendarCacheAdapter(maxSize, Duration.ofSeconds(ttlSeconds));
    }

    @Bean
    @Primary
    @Profile("!docker & !prod")
    public CalendarCachePort standaloneCachePort(CaffeineCalendarCacheAdapter l1) {
        return l1;
    }

    @Bean
    @Primary
    @Profile({"docker", "prod"})
    public TieredCalendarCacheAdapter tieredCacheAdapter(
            CaffeineCalendarCacheAdapter l1,
            StringRedisTemplate redisTemplate,
            @Value("${calensync.cache.l2.ttl-seconds:1800}") long l2TtlSeconds
    ) {
        RedisCalendarCacheAdapter l2 = new RedisCalendarCacheAdapter(redisTemplate, Duration.ofSeconds(l2TtlSeconds));
        return new TieredCalendarCacheAdapter(l1, l2);
    }

    @Bean
    public EventPublisherPort eventPublisherPort() {
        return new LoggingEventPublisherAdapter();
    }

    @Bean
    public CalendarQueryService calendarQueryService(
            CalendarEngine engine,
            CalendarRevisionRepository repository,
            CalendarCachePort cache,
            EventPublisherPort eventPublisher
    ) {
        CalendarQueryService service = new CalendarQueryService(engine, repository, cache, eventPublisher);
        seedDefaultStarterPack(service);
        return service;
    }

    @Bean
    public PrincipalTenantSupplier principalTenantSupplier() {
        // Default dev principal; Phase 3 extracts strictly from OAuth2 JWT SecurityContext.
        return () -> TenantId.of("default");
    }

    @Bean
    public CalenSyncMcpTools calenSyncMcpTools(
            CalendarQueryService queryService,
            PrincipalTenantSupplier tenantSupplier
    ) {
        return new CalenSyncMcpTools(queryService, tenantSupplier);
    }

    @Bean
    public ToolCallbackProvider calenSyncToolCallbackProvider(CalenSyncMcpTools tools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(tools)
                .build();
    }

    @Bean
    public TenantRateLimiter tenantRateLimiter(
            @Value("${calensync.rate-limit.capacity:100}") long capacity,
            @Value("${calensync.rate-limit.refill-seconds:60}") long refillSeconds
    ) {
        return new TenantRateLimiter(capacity, Duration.ofSeconds(refillSeconds));
    }

    @Bean
    public RateLimitFilter rateLimitFilter(
            TenantRateLimiter rateLimiter,
            TenantHeaderResolver tenantResolver
    ) {
        return new RateLimitFilter(rateLimiter, tenantResolver);
    }

    @Bean
    public AdminAuthFilter adminAuthFilter(
            @Value("${calensync.security.admin-api-key:dev-admin-key-change-me}") String adminApiKey
    ) {
        return new AdminAuthFilter(adminApiKey);
    }

    @Bean
    public IngestionLockPort ingestionLockPort() {
        return new InMemoryIngestionLock();
    }

    @Bean
    public DeadLetterQueuePort deadLetterQueuePort() {
        return new InMemoryDeadLetterQueue();
    }

    @Bean
    public DeltaSyncService deltaSyncService(
            CalendarQueryService queryService,
            IngestionLockPort lockPort,
            DeadLetterQueuePort dlqPort
    ) {
        return new DeltaSyncService(queryService, lockPort, dlqPort);
    }

    @Bean
    public CountrySyncService countrySyncService(
            DeltaSyncService deltaSyncService,
            @Value("${calensync.ingestion.nager-base-url:https://date.nager.at}") String nagerBaseUrl,
            @Value("${calensync.ingestion.years-ahead:5}") int yearsAhead
    ) {
        return new CountrySyncService(deltaSyncService, nagerBaseUrl, yearsAhead);
    }

    @Bean
    public Gauge l1CacheHitGauge(MeterRegistry registry, CaffeineCalendarCacheAdapter cache) {
        return Gauge.builder("calensync.cache.l1.hits", cache, c -> c.stats().hitCount())
                .description("Total Caffeine L1 cache hits")
                .register(registry);
    }

    @Bean
    public Gauge l1CacheMissGauge(MeterRegistry registry, CaffeineCalendarCacheAdapter cache) {
        return Gauge.builder("calensync.cache.l1.misses", cache, c -> c.stats().missCount())
                .description("Total Caffeine L1 cache misses")
                .register(registry);
    }

    private void seedDefaultStarterPack(CalendarQueryService service) {
        TenantId defaultTenant = TenantId.of("default");
        Set<DayOfWeek> satSun = Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
        Instant start = Instant.parse("2026-01-01T00:00:00Z");

        service.registerRevision(new CalendarRevision(
                defaultTenant,
                DatasetKey.of("TARGET2-EUR"),
                VersionHash.of("2026-v1"),
                start,
                null,
                satSun,
                new CutOffRule(ZoneId.of("Europe/Berlin"), LocalTime.of(17, 0), LocalTime.of(13, 0)),
                Map.of(
                        LocalDate.of(2026, 1, 1), HolidayEntry.holiday(LocalDate.of(2026, 1, 1), "New Year's Day"),
                        LocalDate.of(2026, 12, 24), HolidayEntry.halfDay(LocalDate.of(2026, 12, 24), "Christmas Eve", LocalTime.of(12, 0)),
                        LocalDate.of(2026, 12, 25), HolidayEntry.holiday(LocalDate.of(2026, 12, 25), "Christmas Day")
                ),
                "\"target2-2026-v1\""
        ));

        service.registerRevision(new CalendarRevision(
                defaultTenant,
                DatasetKey.of("RBI-INR"),
                VersionHash.of("2026-v1"),
                start,
                null,
                satSun,
                CutOffRule.of(ZoneId.of("Asia/Kolkata"), LocalTime.of(16, 30)),
                Map.of(
                        LocalDate.of(2026, 1, 26), HolidayEntry.holiday(LocalDate.of(2026, 1, 26), "Republic Day"),
                        LocalDate.of(2026, 8, 15), HolidayEntry.holiday(LocalDate.of(2026, 8, 15), "Independence Day"),
                        LocalDate.of(2026, 10, 2), HolidayEntry.holiday(LocalDate.of(2026, 10, 2), "Mahatma Gandhi Jayanti")
                ),
                "\"rbi-2026-v1\""
        ));
    }
}
