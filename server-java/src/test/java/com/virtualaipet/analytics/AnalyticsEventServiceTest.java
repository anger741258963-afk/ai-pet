package com.virtualaipet.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

class AnalyticsEventServiceTest {
    private final AnalyticsEventService service = new AnalyticsEventService(mock(JdbcTemplate.class), new ObjectMapper(), mock(PlatformTransactionManager.class));

    @Test void deterministicIdsAreStableAndNeverUseWallClock() {
        String first = AnalyticsEventService.deterministicId(AnalyticsEventType.CHAT_REPLY_SUCCEEDED, "123");
        assertThat(first).isEqualTo("chat_reply_succeeded:123");
        assertThat(AnalyticsEventService.deterministicId(AnalyticsEventType.CHAT_REPLY_SUCCEEDED, "123")).isEqualTo(first);
    }
    @Test void rejectsSensitivePropertiesAfterKeyNormalization() {
        assertThatThrownBy(() -> service.record(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.CHAT_REQUEST_ACCEPTED,
            "chat_request_accepted:1", 1L, 2L, null, null, null, null, Map.of("chatContent", "never-store"))))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("sensitive");
    }
    @Test void rejectsNonCataloguedPropertyAndNestedValue() {
        assertThatThrownBy(() -> service.record(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.ADOPTION_COMPLETED,
            "adoption_completed:1", 1L, 2L, null, null, null, null, Map.of("unknown", "x"))))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.record(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.ADOPTION_COMPLETED,
            "adoption_completed:2", 1L, 2L, null, null, null, null, Map.of("species", Map.of("nested", true)))))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
