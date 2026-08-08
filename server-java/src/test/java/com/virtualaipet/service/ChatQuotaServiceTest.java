package com.virtualaipet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.virtualaipet.api.ApiException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class ChatQuotaServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ChatPolicyCatalog catalog = new ChatPolicyCatalog(100, 30, 20, 1000, 300, 100, 500, 200);
    private final ChatQuotaService quota = new ChatQuotaService(jdbc, catalog);

    @BeforeEach
    void freePlan() {
        when(jdbc.query(contains("FROM user_chat_plan"), any(RowMapper.class), any(Object[].class)))
            .thenReturn(List.of());
    }

    @Test
    void unicodeCodePointLimitIsEnforcedBeforeUsageReservation() {
        assertThatThrownBy(() -> quota.validateMessage(1L, "😀".repeat(101)))
            .isInstanceOfSatisfying(ApiException.class, error ->
                assertThat(error.code()).isEqualTo("CHAT_MESSAGE_TOO_LONG"));
    }

    @Test
    void thirtyOccupiedSlotsRejectTheNextRequestBeforeInsert() {
        when(jdbc.queryForObject(contains("FROM pet WHERE id=? FOR UPDATE"), eq(Long.class), eq(2L)))
            .thenReturn(2L);
        when(jdbc.query(contains("FROM chat_usage_record WHERE pet_id=? AND request_id=?"),
            any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        when(jdbc.queryForObject(contains("usage_status IN ('RESERVED','CONSUMED')"),
            eq(Integer.class), any(Object[].class))).thenReturn(30);

        assertThatThrownBy(() -> quota.reserve(1L, 2L, "PET_1", LocalDate.of(2026, 7, 18), "REQ_31"))
            .isInstanceOfSatisfying(ApiException.class, error ->
                assertThat(error.code()).isEqualTo("CHAT_DAILY_LIMIT_REACHED"));
        verify(jdbc, never()).update(contains("INSERT INTO chat_usage_record"), any(Object[].class));
    }

    @Test
    void successfulReplyConsumesReservedRequestExactlyOnceAndReturnsPolicy() {
        when(jdbc.update(contains("UPDATE chat_usage_record SET consumed=1"), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(contains("consumed=1 AND usage_status='CONSUMED'"),
            eq(Integer.class), any(Object[].class))).thenReturn(7);
        when(jdbc.queryForObject(contains("usage_status IN ('RESERVED','CONSUMED')"),
            eq(Integer.class), any(Object[].class))).thenReturn(7);

        var view = quota.consume(1L, 2L, "PET_1", LocalDate.of(2026, 7, 18), "REQ_7",
            ZoneId.of("Asia/Shanghai"));

        assertThat(view.dailyUsed()).isEqualTo(7);
        assertThat(view.dailyRemaining()).isEqualTo(23);
        assertThat(view.resetAt().getOffset().getTotalSeconds()).isEqualTo(8 * 3600);
        verify(jdbc).update(contains("chat_message_count=chat_message_count+1"), any(Object[].class));
    }

    @Test
    void releasedRequestCanBeReservedAgainWithoutASecondRow() {
        when(jdbc.queryForObject(contains("FROM pet WHERE id=? FOR UPDATE"), eq(Long.class), eq(2L)))
            .thenReturn(2L);
        when(jdbc.query(contains("FROM chat_usage_record WHERE pet_id=? AND request_id=?"),
            any(RowMapper.class), any(Object[].class))).thenReturn(List.of("RELEASED"));
        when(jdbc.queryForObject(contains("usage_status IN ('RESERVED','CONSUMED')"),
            eq(Integer.class), any(Object[].class))).thenReturn(0);

        quota.reserve(1L, 2L, "PET_1", LocalDate.of(2026, 7, 18), "REQ_RETRY");

        verify(jdbc).update(contains("usage_status='RESERVED'"), any(Object[].class));
        verify(jdbc, never()).update(contains("INSERT INTO chat_usage_record"), any(Object[].class));
    }

    @Test
    void consumedRequestReplayDoesNotReserveOrConsumeAgain() {
        when(jdbc.queryForObject(contains("FROM pet WHERE id=? FOR UPDATE"), eq(Long.class), eq(2L)))
            .thenReturn(2L);
        when(jdbc.query(contains("FROM chat_usage_record WHERE pet_id=? AND request_id=?"),
            any(RowMapper.class), any(Object[].class))).thenReturn(List.of("CONSUMED"));

        quota.reserve(1L, 2L, "PET_1", LocalDate.of(2026, 7, 18), "REQ_DONE");

        verify(jdbc, never()).update(contains("INSERT INTO chat_usage_record"), any(Object[].class));
        verify(jdbc, never()).queryForObject(contains("usage_status IN ('RESERVED','CONSUMED')"),
            eq(Integer.class), any(Object[].class));
    }

    @Test
    void providerFailureReleasesReservationWithoutIncrementingDailyAggregate() {
        when(jdbc.update(contains("usage_status='RELEASED'"), any(Object[].class))).thenReturn(1);

        quota.release(2L, "REQ_FAILED");

        verify(jdbc).update(contains("usage_status='RELEASED'"), any(Object[].class));
        verify(jdbc, never()).update(contains("chat_message_count"), any(Object[].class));
    }
}
