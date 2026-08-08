package com.virtualaipet.analytics;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Recomputes each daily row from immutable fact and provider rows; it never incrementally accumulates. */
@Component
public final class AnalyticsUserDailyAggregator {
    private final JdbcTemplate jdbc;
    private final AnalyticsProperties properties;
    public AnalyticsUserDailyAggregator(JdbcTemplate jdbc, AnalyticsProperties properties) { this.jdbc = jdbc; this.properties = properties; }

    @Scheduled(cron = "${virtual-pet.analytics.aggregate-cron:0 10 1 * * *}")
    public void scheduledAggregateYesterday() { if (properties.aggregationEnabled()) aggregate(LocalDate.now(ZoneId.of(properties.defaultTimezone())).minusDays(1)); }

    public void aggregate(LocalDate date) {
        List<Long> users = jdbc.query("""
            SELECT DISTINCT user_id FROM analytics_event WHERE user_id IS NOT NULL
            UNION SELECT DISTINCT user_id FROM provider_call_log WHERE user_id IS NOT NULL
            """, (rs, row) -> rs.getLong(1));
        for (Long userId : users) aggregateUser(date, userId);
    }
    public void aggregateUser(LocalDate date, long userId) {
        String timezone = jdbc.query("SELECT timezone FROM `user` WHERE id=?", (rs, row) -> rs.getString(1), userId)
            .stream().findFirst().filter(value -> value != null && !value.isBlank()).orElse(properties.defaultTimezone());
        ZoneId zone; try { zone = ZoneId.of(timezone); } catch (Exception ignored) { zone = ZoneId.of(properties.defaultTimezone()); timezone = properties.defaultTimezone(); }
        LocalDateTime start = LocalDateTime.ofInstant(date.atStartOfDay(zone).toInstant(), ZoneOffset.UTC);
        LocalDateTime end = LocalDateTime.ofInstant(date.plusDays(1).atStartOfDay(zone).toInstant(), ZoneOffset.UTC);
        Counts events = jdbc.query("""
            SELECT COUNT(*) active_count,
              COALESCE(SUM(event_name='chat_request_accepted'),0) chat_count,
              COALESCE(SUM(event_name='event_advice_submitted'),0) advice_count,
              COALESCE(SUM(event_name='shared_memory_created'),0) shared_count,
              MIN(event_time) first_at, MAX(event_time) last_at
            FROM analytics_event WHERE user_id=? AND event_time>=? AND event_time<?
            """, (rs, row) -> new Counts(rs.getLong("active_count"), rs.getLong("chat_count"), rs.getLong("advice_count"),
                rs.getLong("shared_count"), time(rs, "first_at"), time(rs, "last_at")), userId, start, end).getFirst();
        ProviderCounts providers = jdbc.query("""
            SELECT COUNT(*) calls, COALESCE(SUM(CASE WHEN cost_micros IS NOT NULL THEN cost_micros ELSE 0 END),0) cost,
              COALESCE(SUM(cost_micros IS NULL),0) unknown, MIN(started_at) first_at, MAX(finished_at) last_at
            FROM provider_call_log WHERE user_id=? AND started_at>=? AND started_at<? AND status IN ('SUCCESS','FAILED')
            """, (rs, row) -> new ProviderCounts(rs.getLong("calls"), rs.getLong("cost"), rs.getLong("unknown"),
                time(rs, "first_at"), time(rs, "last_at")), userId, start, end).getFirst();
        LocalDateTime first = earlier(events.first(), providers.first()); LocalDateTime last = later(events.last(), providers.last());
        jdbc.update("""
            INSERT INTO analytics_user_daily(biz_date,user_id,timezone,chat_count,event_advice_count,shared_memory_created_count,
                provider_call_count,provider_cost_micros,unknown_provider_call_count,is_active,first_active_at,last_active_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
            ON DUPLICATE KEY UPDATE timezone=VALUES(timezone),chat_count=VALUES(chat_count),event_advice_count=VALUES(event_advice_count),
              shared_memory_created_count=VALUES(shared_memory_created_count),provider_call_count=VALUES(provider_call_count),
              provider_cost_micros=VALUES(provider_cost_micros),unknown_provider_call_count=VALUES(unknown_provider_call_count),
              is_active=VALUES(is_active),first_active_at=VALUES(first_active_at),last_active_at=VALUES(last_active_at)
            """, date, userId, timezone, events.chat(), events.advice(), events.shared(), providers.calls(), providers.cost(), providers.unknown(),
            events.active() + providers.calls() > 0, first, last);
    }
    private static LocalDateTime time(java.sql.ResultSet rs, String name) throws java.sql.SQLException { Timestamp value = rs.getTimestamp(name); return value == null ? null : value.toLocalDateTime(); }
    private static LocalDateTime earlier(LocalDateTime left, LocalDateTime right) { return left == null ? right : right == null || left.isBefore(right) ? left : right; }
    private static LocalDateTime later(LocalDateTime left, LocalDateTime right) { return left == null ? right : right == null || left.isAfter(right) ? left : right; }
    private record Counts(long active, long chat, long advice, long shared, LocalDateTime first, LocalDateTime last) { }
    private record ProviderCounts(long calls, long cost, long unknown, LocalDateTime first, LocalDateTime last) { }
}
