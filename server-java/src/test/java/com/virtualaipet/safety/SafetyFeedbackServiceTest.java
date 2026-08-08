package com.virtualaipet.safety;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.virtualaipet.api.ApiException;
import com.virtualaipet.api.ApiModels.SafetyFeedbackRequest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class SafetyFeedbackServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final SafetyFeedbackService service = new SafetyFeedbackService(jdbc);

    @Test
    void anotherUsersSafetyAuditCannotBeReported() {
        when(jdbc.query(contains("FROM content_safety_audit"), any(RowMapper.class), any(Object[].class)))
            .thenReturn(List.of());

        assertThatThrownBy(() -> service.create(2L,
            new SafetyFeedbackRequest("SAF_OTHER", "REQ", "FALSE_POSITIVE", "CHAT", null)))
            .isInstanceOfSatisfying(ApiException.class, error -> {
                assertThat(error.status().value()).isEqualTo(404);
                assertThat(error.code()).isEqualTo("SAFETY_AUDIT_NOT_FOUND");
            });
    }
}
