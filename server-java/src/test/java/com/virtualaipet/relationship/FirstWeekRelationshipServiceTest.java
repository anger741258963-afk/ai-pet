package com.virtualaipet.relationship;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.time.AppClock;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class FirstWeekRelationshipServiceTest {
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void relationshipDayUsesAdoptionBusinessDateAndNeverBecomesNegative() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ResultSet row = mock(ResultSet.class);
        when(row.getTimestamp(1)).thenReturn(Timestamp.valueOf("2026-08-03 09:00:00"));
        when(jdbc.query(anyString(), any(RowMapper.class), eq(7L))).thenAnswer(call -> {
            RowMapper mapper = call.getArgument(1);
            return List.of(mapper.mapRow(row, 0));
        });
        AppClock clock = new AppClock(Clock.fixed(Instant.parse("2026-08-03T01:00:00Z"), ZoneOffset.UTC), false);
        FirstWeekRelationshipService service = new FirstWeekRelationshipService(jdbc, new ObjectMapper(), null, clock);

        assertThat(service.relationshipDay(7L, LocalDate.of(2026, 8, 3))).isZero();
        assertThat(service.relationshipDay(7L, LocalDate.of(2026, 8, 6))).isEqualTo(3);
        assertThat(service.relationshipDay(7L, LocalDate.of(2026, 8, 1))).isZero();
    }
}
