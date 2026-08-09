package com.virtualaipet.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.time.AppClock;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class ProfileOverviewServiceTest {
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void overviewUsesBusinessDateAndOnlyConfirmedMemoryFacts() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ResultSet petRow = mock(ResultSet.class);
        when(petRow.getLong("id")).thenReturn(7L);
        when(petRow.getString("pet_no")).thenReturn("PET_001");
        when(petRow.getString("name")).thenReturn("栗子");
        when(petRow.getString("growth_stage")).thenReturn("CHILD");
        when(petRow.getTimestamp("birth_time")).thenReturn(Timestamp.valueOf("2026-07-16 23:30:00"));
        when(petRow.getString("personality")).thenReturn("{\"ATTACHMENT\":75}");
        when(petRow.getString("timezone")).thenReturn("Asia/Shanghai");
        when(petRow.getInt("bond")).thenReturn(8);
        when(petRow.getInt("trust")).thenReturn(8);
        when(petRow.getInt("familiarity")).thenReturn(8);
        when(jdbc.query(anyString(), any(RowMapper.class), eq("PET_001"))).thenAnswer(call -> {
            RowMapper mapper = call.getArgument(1);
            return List.of(mapper.mapRow(petRow, 0));
        });
        when(jdbc.query(anyString(), any(RowMapper.class), eq(7L))).thenReturn(List.of());
        when(jdbc.queryForObject("SELECT COUNT(*) FROM shared_memory WHERE pet_id=?", Integer.class, 7L)).thenReturn(2);
        when(jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id=? AND status='COMPLETED'", Integer.class, 7L)).thenReturn(1);
        when(jdbc.queryForObject(contains("FROM pet_memory"), eq(Integer.class), eq(7L), any(LocalDateTime.class))).thenReturn(3);
        ResultSet sharedRow = mock(ResultSet.class);
        when(sharedRow.getLong("id")).thenReturn(8L);
        when(sharedRow.getString("title")).thenReturn("树林边缘的小翎");
        when(sharedRow.getString("content")).thenReturn("《受伤的小翎》告一段落了。我最后选择了把小翎带回小屋照顾。");
        when(sharedRow.getString("memory_type")).thenReturn("EVENT");
        when(sharedRow.getString("snapshot")).thenReturn("{\"petDecision\":\"RESCUE_HOME\"}");
        when(sharedRow.getTimestamp("occurred_at")).thenReturn(Timestamp.valueOf("2026-07-18 09:00:00"));
        when(jdbc.query(contains("SELECT id,title,content,memory_type"), any(RowMapper.class), eq(7L))).thenAnswer(call -> {
            RowMapper mapper = call.getArgument(1);
            return List.of(mapper.mapRow(sharedRow, 0));
        });
        ResultSet relationshipRow = mock(ResultSet.class);
        when(relationshipRow.getString("memory_type")).thenReturn("RELATIONSHIP");
        when(relationshipRow.getString("subject")).thenReturn("NAMING");
        when(relationshipRow.getString("content")).thenReturn("{\"summary\":\"你为我取了名字“小灰”。\"}");
        when(jdbc.query(contains("SELECT memory_type,subject"), any(RowMapper.class), eq(7L), any(LocalDateTime.class))).thenAnswer(call -> {
            RowMapper mapper = call.getArgument(1);
            return List.of(mapper.mapRow(relationshipRow, 0));
        });

        AppClock clock = new AppClock(Clock.fixed(Instant.parse("2026-07-19T00:30:00Z"), ZoneOffset.UTC), false);
        var overview = new ProfileOverviewService(jdbc, new ObjectMapper(), clock).overview("PET_001");

        assertThat(overview.pet().companionDays()).isEqualTo(4);
        assertThat(overview.pet().personalityDisplayName()).isEqualTo("黏人");
        assertThat(overview.pet().relationshipStageCode()).isEqualTo("FAMILIAR_COMPANION");
        assertThat(overview.pet().relationshipStageDisplayName()).isEqualTo("正在慢慢熟悉彼此");
        assertThat(overview.growth().sharedMemoryCount()).isEqualTo(2);
        assertThat(overview.growth().confirmedMemoryCount()).isEqualTo(3);
        assertThat(overview.growth().completedExperienceCount()).isEqualTo(1);
        assertThat(overview.latestSharedMemory().memoryId()).isEqualTo(8);
        assertThat(overview.latestSharedMemory().summary()).startsWith("《受伤的小翎》告一段落了");
        assertThat(overview.latestSharedMemory().displaySummary()).isEqualTo("你和栗子一起把小翎带回小屋照顾。");
        assertThat(overview.latestSharedMemory().displaySummary()).doesNotContain("受伤的小翎");
        assertThat(overview.latestRelationshipMemory().group()).isEqualTo("关于我们");
        assertThat(overview.latestRelationshipMemory().content()).isEqualTo("你为我取了名字“小灰”。");
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void relationshipTimelineFactHasNoSharedMemoryNavigationTarget() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ResultSet petRow = mock(ResultSet.class);
        when(petRow.getLong("id")).thenReturn(7L);
        when(petRow.getString("pet_no")).thenReturn("PET_001");
        when(petRow.getString("name")).thenReturn("栗子");
        when(petRow.getString("growth_stage")).thenReturn("CHILD");
        when(petRow.getTimestamp("birth_time")).thenReturn(Timestamp.valueOf("2026-07-16 23:30:00"));
        when(petRow.getString("personality")).thenReturn("{}");
        when(petRow.getString("timezone")).thenReturn("Asia/Shanghai");
        when(jdbc.query(anyString(), any(RowMapper.class), eq("PET_001"))).thenAnswer(call -> {
            RowMapper mapper = call.getArgument(1);
            return List.of(mapper.mapRow(petRow, 0));
        });
        ResultSet memoryRow = mock(ResultSet.class);
        when(memoryRow.getLong("id")).thenReturn(31L);
        when(memoryRow.getString("source_type")).thenReturn("RELATIONSHIP_MEMORY");
        when(memoryRow.getString("title")).thenReturn(null);
        when(memoryRow.getString("memory_type")).thenReturn("PET_PREFERENCE");
        when(memoryRow.getString("subject")).thenReturn("HEAD");
        when(memoryRow.getString("content")).thenReturn("{\"text\":\"它开始习惯你摸它的头。\"}");
        when(memoryRow.getTimestamp("occurred_at")).thenReturn(Timestamp.valueOf("2026-07-19 10:00:00"));
        when(jdbc.query(anyString(), any(RowMapper.class), eq(7L), eq(7L))).thenAnswer(call -> {
            RowMapper mapper = call.getArgument(1);
            return List.of(mapper.mapRow(memoryRow, 0));
        });
        when(jdbc.queryForObject("SELECT COUNT(*) FROM shared_memory WHERE pet_id=?", Integer.class, 7L)).thenReturn(0);
        when(jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id=? AND status='COMPLETED'", Integer.class, 7L)).thenReturn(0);

        var overview = new ProfileOverviewService(jdbc, new ObjectMapper(), new AppClock(Clock.systemUTC(), false)).overview("PET_001");

        assertThat(overview.milestones()).singleElement().satisfies(milestone -> {
            assertThat(milestone.title()).isEqualTo("它开始习惯你摸它的头。");
            assertThat(milestone.relatedMemoryId()).isNull();
            assertThat(milestone.relatedEventRecordId()).isNull();
        });
    }
}
