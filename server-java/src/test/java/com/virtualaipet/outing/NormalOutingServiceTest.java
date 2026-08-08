package com.virtualaipet.outing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.virtualaipet.api.ApiException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

class NormalOutingServiceTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 8, 2, 10, 0);

    @Test
    void normalOutingDurationIsFixedAtSixtySeconds() {
        assertThat(new NormalOutingService(mock(JdbcTemplate.class)).durationSeconds()).isEqualTo(60);
    }

    @Test
    void startsOnlyFromHomeAndPersistsTheServerOwnedDeadline() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(contains("current_status = 'NORMAL_OUTING'"), any(), any(), any(), any(), any())).thenReturn(1);
        NormalOutingService service = new NormalOutingService(jdbc);

        service.start(7, NOW);

        verify(jdbc).update(contains("state_expected_end_at = DATE_ADD"), eq(NOW), eq(NOW), eq(60), eq(NOW), eq(7L));
    }

    @Test
    void rejectsStartWhenThePetIsAlreadyBusy() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        NormalOutingService service = new NormalOutingService(jdbc);

        assertThatThrownBy(() -> service.start(7, NOW))
            .isInstanceOf(ApiException.class)
            .extracting(error -> ((ApiException) error).status())
            .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void recallAndDueCompletionOnlyTargetNormalOuting() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(contains("current_status = 'NORMAL_OUTING'"), any(), any(), any(), any())).thenReturn(1);
        when(jdbc.update(contains("AND current_status = 'NORMAL_OUTING'"), any(), any(), any())).thenReturn(1);
        NormalOutingService service = new NormalOutingService(jdbc);

        assertThat(service.completeIfDue(7, NOW)).isTrue();
        assertThat(service.recall(7, NOW)).isTrue();
        verify(jdbc, times(2)).update(contains("state_expected_end_at <="), eq(NOW), eq(NOW), eq(7L), eq(NOW));
    }

    @Test
    void duplicateStartKeepsTheSingleActiveNormalOuting() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(contains("current_status='NORMAL_OUTING'"), eq(Integer.class), eq(7L))).thenReturn(1);
        NormalOutingService service = new NormalOutingService(jdbc);

        service.start(7, NOW);

        verify(jdbc).queryForObject(contains("current_status='NORMAL_OUTING'"), eq(Integer.class), eq(7L));
    }
}
