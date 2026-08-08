package com.virtualaipet.timeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiException;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class PetTimelineServiceTest {
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void mergesOnlySupportedSharedAndDurableGrowthFactsWithStableCursor() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ResultSet pet = pet();
        ResultSet event = shared(29L, "EVENT", "门外的蓝色微光", "你建议它小心地靠近观察。", "2026-07-24 18:30:00", true);
        ResultSet companion = shared(28L, "COMPANION", "安静的傍晚", "你们在湖边小屋待了一会儿。", "2026-07-23 18:30:00", false);
        ResultSet habit = growth(18L, "INTERACTION_HABIT", "HEAD", "{\"text\":\"它开始喜欢被摸头。\"}", "2026-07-24 17:30:00");
        ResultSet adoption = growth(17L, "SHARED_IMPORTANT_EVENT", "ADOPTION", "{\"text\":\"你们开始一起生活。\"}", "2026-07-22 10:00:00");
        stubPet(jdbc, pet);
        when(jdbc.query(anyString(), any(RowMapper.class), eq(7L))).thenAnswer(call -> {
            String sql = call.getArgument(0);
            RowMapper mapper = call.getArgument(1);
            if (sql.contains("FROM shared_memory")) {
                return List.of(mapper.mapRow(event, 0), mapper.mapRow(companion, 1));
            }
            return List.of(mapper.mapRow(habit, 0), mapper.mapRow(adoption, 1));
        });

        PetTimelineService service = new PetTimelineService(jdbc, new ObjectMapper());
        var first = service.list("PET_001", "ALL", false, 2, null);

        assertThat(first.items()).extracting(PetTimelineService.Item::timelineType)
            .containsExactly("SHARED_MEMORY", "GROWTH_MILESTONE");
        assertThat(first.items()).extracting(PetTimelineService.Item::subType)
            .containsExactly("EVENT", "INTERACTION_HABIT");
        assertThat(first.items().getFirst().favorite()).isTrue();
        assertThat(first.nextCursor()).isNotBlank();

        var second = service.list("PET_001", "ALL", false, 2, first.nextCursor());
        assertThat(second.items()).extracting(PetTimelineService.Item::targetId)
            .containsExactly(28L, 17L)
            .doesNotContainAnyElementsOf(first.items().stream().map(PetTimelineService.Item::targetId).toList());
        assertThat(second.nextCursor()).isNull();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void filtersSharedFavoritesWithoutReturningGrowthOrInternalMemory() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ResultSet favorite = shared(29L, "EVENT", "门外的蓝色微光", "摘要", "2026-07-24 18:30:00", true);
        stubPet(jdbc, pet());
        when(jdbc.query(anyString(), any(RowMapper.class), eq(7L))).thenAnswer(call -> {
            String sql = call.getArgument(0);
            RowMapper mapper = call.getArgument(1);
            assertThat(sql).contains("shared_memory_favorite");
            return List.of(mapper.mapRow(favorite, 0));
        });

        var page = new PetTimelineService(jdbc, new ObjectMapper()).list("PET_001", "ALL", true, 20, null);

        assertThat(page.items()).singleElement().satisfies(item -> {
            assertThat(item.timelineType()).isEqualTo("SHARED_MEMORY");
            assertThat(item.targetId()).isEqualTo(29L);
            assertThat(item.favorite()).isTrue();
        });
    }

    @Test
    void rejectsUnsupportedTypeAndMalformedCursor() {
        PetTimelineService service = new PetTimelineService(mock(JdbcTemplate.class), new ObjectMapper());
        assertThatThrownBy(() -> service.list("PET_001", "INTERNAL_MEMORY", false, 20, null))
            .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list("PET_001", "ALL", false, 20, "broken"))
            .isInstanceOf(ApiException.class);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void stubPet(JdbcTemplate jdbc, ResultSet pet) throws Exception {
        when(jdbc.query(anyString(), any(RowMapper.class), eq("PET_001"))).thenAnswer(call -> {
            RowMapper mapper = call.getArgument(1);
            return List.of(mapper.mapRow(pet, 0));
        });
    }

    private static ResultSet pet() throws Exception {
        ResultSet row = mock(ResultSet.class);
        when(row.getLong("id")).thenReturn(7L);
        when(row.getString("timezone")).thenReturn("Asia/Shanghai");
        return row;
    }

    private static ResultSet shared(long id, String type, String title, String content, String time, boolean favorite) throws Exception {
        ResultSet row = mock(ResultSet.class);
        when(row.getLong("id")).thenReturn(id);
        when(row.getString("memory_type")).thenReturn(type);
        when(row.getString("title")).thenReturn(title);
        when(row.getString("content")).thenReturn(content);
        when(row.getTimestamp("occurred_at")).thenReturn(Timestamp.valueOf(time));
        when(row.getBoolean("favorite")).thenReturn(favorite);
        return row;
    }

    private static ResultSet growth(long id, String type, String subject, String content, String time) throws Exception {
        ResultSet row = mock(ResultSet.class);
        when(row.getLong("id")).thenReturn(id);
        when(row.getString("memory_type")).thenReturn(type);
        when(row.getString("subject")).thenReturn(subject);
        when(row.getString("content")).thenReturn(content);
        when(row.getTimestamp("created_at")).thenReturn(Timestamp.valueOf(time));
        return row;
    }
}
