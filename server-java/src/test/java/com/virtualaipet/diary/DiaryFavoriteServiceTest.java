package com.virtualaipet.diary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.virtualaipet.api.ApiException;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class DiaryFavoriteServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final DiaryFavoriteService service = new DiaryFavoriteService(jdbc);
    private final LocalDate date = LocalDate.of(2026, 7, 17);

    @Test
    void favoriteAndUnfavoriteUseIdempotentWrites() throws Exception {
        mockDiary(10L, 20L);

        assertThat(service.setFavorite("PET_1", date, true).favorite()).isTrue();
        assertThat(service.setFavorite("PET_1", date, true).favorite()).isTrue();
        assertThat(service.setFavorite("PET_1", date, false).favorite()).isFalse();

        verify(jdbc, times(2)).update(
            org.mockito.ArgumentMatchers.contains("INSERT IGNORE"),
            eq(20L),
            eq(10L));
        verify(jdbc).update(
            org.mockito.ArgumentMatchers.startsWith("DELETE FROM pet_diary_favorite"),
            eq(20L),
            eq(10L));
    }

    @Test
    void missingOrForeignDiaryCannotBeFavorited() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        assertThatThrownBy(() -> service.setFavorite("OTHER_PET", date, true))
            .isInstanceOfSatisfying(ApiException.class,
                failure -> assertThat(failure.status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void mockDiary(long diaryId, long petId) throws Exception {
        ResultSet row = mock(ResultSet.class);
        when(row.getLong("id")).thenReturn(diaryId);
        when(row.getLong("pet_id")).thenReturn(petId);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            RowMapper mapper = invocation.getArgument(1);
            return List.of(mapper.mapRow(row, 0));
        });
    }
}
