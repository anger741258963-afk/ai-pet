package com.virtualaipet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class PetProfileSettingsServiceTest {
    private final JdbcTemplate jdbc = org.mockito.Mockito.mock(JdbcTemplate.class);
    private final PetProfileSettingsService service = new PetProfileSettingsService(jdbc);
    private final LocalDateTime now = LocalDateTime.of(2026, 7, 19, 18, 0);

    @Test
    void unspecifiedGenderAnswersClearlyWithoutProvider() {
        var result = service.resolve(7L, "UNSPECIFIED", "你是弟弟还是妹妹？", 31L, now);

        assertThat(result.intent().name()).isEqualTo("PET_GENDER_QUERY");
        assertThat(result.reply()).contains("还没有给我设定");
    }

    @Test
    void assignmentCreatesCandidateWithoutChangingAuthoritativePet() {
        var result = service.resolve(7L, "UNSPECIFIED", "你是弟弟", 31L, now);

        assertThat(result.intent().name()).isEqualTo("PET_GENDER_ASSIGNMENT");
        assertThat(result.suggestedAction()).isEqualTo("PROFILE_GENDER_CONFIRM:MALE");
        verify(jdbc).update(contains("INSERT IGNORE INTO pet_profile_change_candidate"), eq(7L), eq("MALE"), eq(31L), eq(31L), eq(now));
        verify(jdbc, never()).update(contains("UPDATE pet SET gender"), any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void confirmationPersistsMaleGenderOnlyAfterCandidateExists() throws Exception {
        ResultSet row = org.mockito.Mockito.mock(ResultSet.class);
        when(row.getLong(1)).thenReturn(88L);
        when(row.getString(2)).thenReturn("MALE");
        when(jdbc.query(contains("SELECT id,proposed_value"), any(RowMapper.class), eq(7L)))
            .thenAnswer(call -> List.of(((RowMapper<Object>) call.getArgument(1)).mapRow(row, 0)));

        var result = service.resolve(7L, "UNSPECIFIED", "确认设置", 32L, now);

        assertThat(result.intent().name()).isEqualTo("PET_GENDER_CONFIRM");
        assertThat(result.reply()).contains("弟弟");
        verify(jdbc).update("UPDATE pet SET gender=? WHERE id=?", "MALE", 7L);
        verify(jdbc).update(contains("status='CONFIRMED'"), eq(now), eq(88L));
    }

    @Test
    void cancellationDoesNotChangeAuthoritativeGender() {
        when(jdbc.update(contains("status='CANCELLED'"), eq(now), eq(7L))).thenReturn(1);

        var result = service.resolve(7L, "UNSPECIFIED", "不要设置性别", 33L, now);

        assertThat(result.intent().name()).isEqualTo("PET_GENDER_CANCEL");
        assertThat(result.reply()).contains("先不设置");
        verify(jdbc, never()).update(contains("UPDATE pet SET gender"), any(), any());
    }

    @Test
    void memoryCommandIsNeverTreatedAsGenderConfirmation() {
        assertThat(service.resolve(7L, "UNSPECIFIED", "把这件事记下来", 34L, now)).isNull();
    }

    @Test
    void profileQuestionsNeverCreateOrConfirmAChange() {
        assertThat(service.resolve(7L, "UNSPECIFIED", "你是弟弟吗？", 35L, now).intent().name())
            .isEqualTo("PET_GENDER_QUERY");
        assertThat(service.resolve(7L, "UNSPECIFIED", "确认设置了吗？", 36L, now).intent().name())
            .isEqualTo("PET_GENDER_QUERY");
        verify(jdbc, never()).update(any(String.class), any(Object[].class));
    }
}
