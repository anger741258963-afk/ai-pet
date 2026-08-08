package com.virtualaipet.memory;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.sql.ResultSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class SharedMemoryServiceTest {
    private final JdbcTemplate jdbc = org.mockito.Mockito.mock(JdbcTemplate.class);
    private final SharedMemoryService service = new SharedMemoryService(jdbc, new ObjectMapper());

    @Test
    @SuppressWarnings("unchecked")
    void explicitUserRequestCreatesOneCompanionMemoryWithStableMessageKey() {
        ResultSet source = org.mockito.Mockito.mock(ResultSet.class);
        try {
            when(source.getLong("id")).thenReturn(30L);
            when(source.getString("content")).thenReturn("今天我顺利完成了面试。");
        } catch (Exception exception) { throw new AssertionError(exception); }
        when(jdbc.query(contains("FROM pet_chat_message"), any(RowMapper.class), eq(7L), eq(31L), any(LocalDateTime.class)))
            .thenAnswer(invocation -> List.of(((RowMapper<Object>) invocation.getArgument(1)).mapRow(source, 0)));

        var result = service.recordExplicitRequest(7L, 31L, "把这件事记下来", LocalDateTime.of(2026, 7, 19, 10, 0));

        org.junit.jupiter.api.Assertions.assertTrue(result.recorded());
        verify(jdbc).update(contains("INSERT IGNORE INTO shared_memory"), eq(7L), eq(30L),
            eq("CHAT_MESSAGE:30:COMPANION"), any(String.class), any(String.class), any(LocalDateTime.class));
    }

    @Test
    void greetingDoesNotCreateSharedMemory() {
        service.recordExplicitRequest(7L, 31L, "你好，今天怎么样？", LocalDateTime.of(2026, 7, 19, 10, 0));

        verify(jdbc, never()).update(contains("INSERT IGNORE INTO shared_memory"), any(), any(), any(), any(), any(), any());
    }

    @Test
    void explicitRequestWithoutEarlierUserMessageAsksForContextAndWritesNothing() {
        when(jdbc.query(contains("FROM pet_chat_message"), any(RowMapper.class), eq(7L), eq(31L), any(LocalDateTime.class))).thenReturn(List.of());

        var result = service.recordExplicitRequest(7L, 31L, "把这件事记下来", LocalDateTime.of(2026, 7, 19, 10, 0));

        org.junit.jupiter.api.Assertions.assertTrue(result.contextRequired());
        verify(jdbc, never()).update(contains("INSERT IGNORE INTO shared_memory"), any(), any(), any(), any(), any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void completedStoryCreatesOneEventMemoryWithStableEventKey() throws Exception {
        ResultSet result = org.mockito.Mockito.mock(ResultSet.class);
        when(result.getLong("id")).thenReturn(99L);
        when(result.getLong("pet_id")).thenReturn(7L);
        when(result.getString("event_id")).thenReturn("D01_FOREST_BLUE_LIGHT");
        when(result.getString("user_choice")).thenReturn("CAREFUL_OBSERVE");
        when(result.getString("pet_decision")).thenReturn("CAREFUL_OBSERVE");
        when(result.getString("result_json")).thenReturn("{\"facts\":[{\"factCode\":\"FOUND_SMALL_FOOTPRINTS\"}]}");
        when(result.getString("current_location")).thenReturn("MIST_FOREST_EDGE");
        when(result.getString("current_action")).thenReturn("WALK");
        when(result.getInt("mood")).thenReturn(72);
        when(result.getString("personality")).thenReturn("{\"type\":\"GENTLE\"}");
        when(jdbc.query(contains("FROM pet_event_record"), any(RowMapper.class), eq(99L)))
            .thenAnswer(invocation -> List.of(((RowMapper<Object>) invocation.getArgument(1)).mapRow(result, 0)));

        service.recordCompletedEvent(99L, LocalDateTime.of(2026, 7, 19, 10, 0));

        verify(jdbc).update(contains("INSERT IGNORE INTO shared_memory"), eq(7L), eq("EVENT"),
            eq("USER_ADVICE_CHANGED_RESULT"), eq("STORY_EVENT"), eq(99L),
            eq("STORY_EVENT:99:EVENT_MEMORY"), any(String.class), any(String.class), any(String.class),
            any(String.class), eq(85), any(LocalDateTime.class));
    }
}
