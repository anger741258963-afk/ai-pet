package com.virtualaipet.diary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.ai.PetContentService;
import com.virtualaipet.time.AppClock;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;

class DailyDiaryReadServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final DailyDiaryService service = new DailyDiaryService(
        jdbc,
        new ObjectMapper(),
        mock(PetContentService.class),
        mock(AppClock.class),
        mock(PlatformTransactionManager.class),
        21,
        3,
        60
    );

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void favoriteQueryReadsOnlyRowsJoinedToPersistedFavorites() throws Exception {
        ResultSet pet = petRow();
        ResultSet diary = mock(ResultSet.class);
        when(diary.getObject("biz_date", LocalDate.class)).thenReturn(LocalDate.of(2026, 7, 17));
        when(diary.getString("title")).thenReturn("真实日记");
        when(diary.getString("content")).thenReturn("来自数据库的共同记忆");
        when(diary.getString("emotion")).thenReturn("WARM");
        when(diary.getString("generation_status")).thenReturn("FALLBACK");
        when(diary.getString("metadata")).thenReturn("{}");
        when(diary.getTimestamp("created_at")).thenReturn(Timestamp.valueOf(LocalDateTime.of(2026, 7, 17, 21, 0)));
        when(diary.getBoolean("favorite")).thenReturn(true);

        AtomicReference<String> favoriteSql = new AtomicReference<>();
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            RowMapper mapper = invocation.getArgument(1);
            if (sql.contains("FROM pet p JOIN `user`")) return List.of(mapper.mapRow(pet, 0));
            favoriteSql.set(sql);
            return List.of(mapper.mapRow(diary, 0));
        });

        List<DailyDiaryService.DiarySummary> result = service.listFavoriteDiaries("PET_1", 20, null);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().favorite()).isTrue();
        assertThat(favoriteSql.get()).contains("JOIN pet_diary_favorite", "WHERE d.pet_id=?");
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void emptyDiaryListDoesNotMaterializeAnyDiary() throws Exception {
        ResultSet pet = petRow();
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            RowMapper mapper = invocation.getArgument(1);
            return sql.contains("FROM pet p JOIN `user`") ? List.of(mapper.mapRow(pet, 0)) : List.of();
        });

        assertThat(service.listDiaries("PET_1", 20, null)).isEmpty();
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void listUsesStableCreatedAtCursorOrderAndReturnsServerReadFields() throws Exception {
        ResultSet pet = petRow();
        ResultSet diary = diaryRow();
        when(diary.getLong("id")).thenReturn(9L);
        when(diary.getBoolean("is_read")).thenReturn(true);
        when(diary.getTimestamp("read_at")).thenReturn(Timestamp.valueOf(LocalDateTime.of(2026, 7, 17, 21, 3)));
        AtomicReference<String> listSql = new AtomicReference<>();
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            RowMapper mapper = invocation.getArgument(1);
            if (sql.contains("FROM pet p JOIN `user`")) return List.of(mapper.mapRow(pet, 0));
            listSql.set(sql);
            return List.of(mapper.mapRow(diary, 0));
        });

        DailyDiaryService.DiarySummary result = service.listDiaries("PET_1", 20, null).getFirst();

        assertThat(listSql.get()).contains("ORDER BY d.created_at DESC,d.id DESC");
        assertThat(result.diaryId()).isEqualTo(9L);
        assertThat(result.read()).isTrue();
        assertThat(result.readAt()).isEqualTo(LocalDateTime.of(2026, 7, 17, 21, 3));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void openingDiaryUsesAnIdempotentServerReadUpdate() throws Exception {
        ResultSet pet = petRow();
        ResultSet diary = diaryRow();
        when(diary.getLong("id")).thenReturn(9L);
        when(diary.getBoolean("is_read")).thenReturn(false, true);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            RowMapper mapper = invocation.getArgument(1);
            if (sql.contains("FROM pet p JOIN `user`")) return List.of(mapper.mapRow(pet, 0));
            return List.of(mapper.mapRow(diary, 0));
        });

        service.getDiary("PET_1", LocalDate.of(2026, 7, 17));

        verify(jdbc).update(org.mockito.ArgumentMatchers.contains("WHERE id=? AND is_read=0"), any(Object[].class));
    }

    private ResultSet diaryRow() throws Exception {
        ResultSet diary = mock(ResultSet.class);
        when(diary.getObject("biz_date", LocalDate.class)).thenReturn(LocalDate.of(2026, 7, 17));
        when(diary.getString("title")).thenReturn("真实日记");
        when(diary.getString("content")).thenReturn("来自数据库的共同记忆");
        when(diary.getString("emotion")).thenReturn("WARM");
        when(diary.getString("generation_status")).thenReturn("FALLBACK");
        when(diary.getString("metadata")).thenReturn("{}");
        when(diary.getTimestamp("created_at")).thenReturn(Timestamp.valueOf(LocalDateTime.of(2026, 7, 17, 21, 0)));
        return diary;
    }

    private ResultSet petRow() throws Exception {
        ResultSet pet = mock(ResultSet.class);
        when(pet.getLong("id")).thenReturn(20L);
        when(pet.getLong("user_id")).thenReturn(10L);
        when(pet.getString("pet_no")).thenReturn("PET_1");
        when(pet.getString("name")).thenReturn("回声");
        when(pet.getString("species")).thenReturn("CAT");
        when(pet.getString("timezone")).thenReturn("Asia/Shanghai");
        when(pet.getTimestamp("birth_time")).thenReturn(Timestamp.valueOf(LocalDateTime.of(2026, 7, 17, 8, 0)));
        return pet;
    }
}
