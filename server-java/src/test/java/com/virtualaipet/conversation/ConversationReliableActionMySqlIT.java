package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.virtualaipet.chat.ChatIntent;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Real MySQL gates. The launcher always creates and drops a uniquely named database. */
@SpringBootTest(properties = {
    "virtual-pet.ai.mode=template",
    "virtual-pet.push.enabled=false",
    "virtual-pet.push.dispatcher-enabled=false",
    "virtual-pet.analytics.aggregation-enabled=false"
})
@EnabledIfSystemProperty(named = "conversation.mysql.it", matches = "true")
class ConversationReliableActionMySqlIT {
    @Autowired JdbcTemplate jdbc;
    @Autowired RelevantMemoryRetriever retriever;
    @Autowired ReliableActionService actions;

    private long petId;
    private String petNo;
    private final LocalDateTime now = LocalDateTime.of(2026, 8, 4, 12, 0);

    @BeforeEach
    void seed() {
        String suffix = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO `user`(user_no,auth_type,device_id,timezone) VALUES (?,'DEVICE',?,'Asia/Shanghai')",
            "USR_CONV_" + suffix, "CONVERSATION-IT-" + suffix);
        long userId = jdbc.queryForObject("SELECT id FROM `user` WHERE device_id=?", Long.class,
            "CONVERSATION-IT-" + suffix);
        petNo = "PET_CONV_" + suffix;
        jdbc.update("INSERT INTO pet(user_id,pet_no,species,name,birth_time) VALUES (?,?,'CAT','团子',?)",
            userId, petNo, now.minusDays(2));
        petId = jdbc.queryForObject("SELECT id FROM pet WHERE pet_no=?", Long.class, petNo);
        jdbc.update("INSERT INTO pet_state(pet_id,current_status,current_location,current_action,personality_json,state_started_at,last_advance_time) VALUES (?,'HOME_IDLE','LAKE_HOUSE','IDLE',CAST('{}' AS JSON),?,?)",
            petId, now, now);
    }

    @Test
    void relevantMemoryEditAndDeleteAreImmediatelyVisible() {
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,valid_from,valid_until,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'USER_UPCOMING_EVENT','JOB_INTERVIEW',JSON_OBJECT('sourceText','我周五面试','summary','周五面试','eventDate','2026-08-07'),80,1,'ACTIVE',?,?,JSON_ARRAY('面试'),'IT:INTERVIEW',1)",
            petId, now.minusDays(1), now.plusDays(10));
        long interviewId = jdbc.queryForObject("SELECT id FROM pet_memory WHERE pet_id=? AND dedup_key='IT:INTERVIEW'", Long.class, petId);
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,recall_tags,dedup_key,is_user_confirmed,is_important) VALUES (?,'USER_PREFERENCE','HOT_COFFEE',JSON_OBJECT('sourceText','我喜欢热咖啡','summary','喜欢热咖啡'),99,1,'ACTIVE',JSON_ARRAY('咖啡'),'IT:COFFEE',1,1)", petId);

        List<RetrievedMemory> first = retriever.retrieve(petId, "我之前说面试是哪天", ChatIntent.MEMORY_COMMAND, now, 3);
        assertThat(first).extracting(RetrievedMemory::id).contains(interviewId);
        assertThat(first).extracting(RetrievedMemory::text).noneMatch(value -> value.contains("咖啡"));

        ActionResult corrected = actions.execute(reality("NONE", "HOME_IDLE"), "不是周五，是周六", 9004).orElseThrow();
        assertThat(corrected.status()).isEqualTo(ActionStatus.SUCCESS);
        List<RetrievedMemory> edited = retriever.retrieve(petId, "面试是周六吗", ChatIntent.MEMORY_COMMAND, now.plusMinutes(20), 3);
        assertThat(edited).extracting(RetrievedMemory::text).contains("周六面试").noneMatch(value -> value.contains("周五"));

        ActionResult forgotten = actions.execute(reality("NONE", "HOME_IDLE"), "忘掉面试", 9005).orElseThrow();
        assertThat(forgotten.status()).isEqualTo(ActionStatus.SUCCESS);
        List<RetrievedMemory> deleted = retriever.retrieve(petId, "我之前说面试是哪天", ChatIntent.MEMORY_COMMAND, now.plusHours(2), 3);
        assertThat(deleted).extracting(RetrievedMemory::id).doesNotContain(interviewId);
    }

    @Test
    void normalRecallExecutesBeforeClaimAndStoryRecallIsRejected() {
        jdbc.update("UPDATE pet_state SET current_status='NORMAL_OUTING',current_location='NEIGHBORHOOD',current_action='WALK',state_expected_end_at=? WHERE pet_id=?",
            now.plusSeconds(60), petId);
        ActionResult normal = actions.execute(reality("NORMAL", "NORMAL_OUTING"), "回家吧", 9001).orElseThrow();
        assertThat(normal.status()).isEqualTo(ActionStatus.SUCCESS);
        assertThat(normal.userSafeMessageHint()).contains("已经回到");
        assertThat(jdbc.queryForObject("SELECT current_status FROM pet_state WHERE pet_id=?", String.class, petId)).isEqualTo("HOME_IDLE");

        jdbc.update("UPDATE pet_state SET current_status='OUTING',current_location='MIST_FOREST',current_action='WALK',state_expected_end_at=? WHERE pet_id=?",
            now.plusMinutes(2), petId);
        ActionResult story = actions.execute(reality("STORY", "OUTING"), "回来吧", 9002).orElseThrow();
        assertThat(story.status()).isEqualTo(ActionStatus.REJECTED);
        assertThat(story.userSafeMessageHint()).doesNotContain("已经回家");
        assertThat(jdbc.queryForObject("SELECT current_status FROM pet_state WHERE pet_id=?", String.class, petId)).isEqualTo("OUTING");
    }

    @Test
    void unsupportedCapabilityCreatesNoBusinessSideEffect() {
        Integer memoryBefore = jdbc.queryForObject("SELECT COUNT(*) FROM pet_memory WHERE pet_id=?", Integer.class, petId);
        Integer careBefore = jdbc.queryForObject("SELECT COUNT(*) FROM pet_care_interaction WHERE pet_id=?", Integer.class, petId);
        Integer versionBefore = jdbc.queryForObject("SELECT version FROM pet_state WHERE pet_id=?", Integer.class, petId);
        ActionResult result = actions.execute(reality("NONE", "HOME_IDLE"), "一分钟后提醒我", 9003).orElseThrow();
        assertThat(result.status()).isEqualTo(ActionStatus.UNSUPPORTED);
        assertThat(result.userSafeMessageHint()).contains("不能创建真的闹钟").doesNotContain("设置好了");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pet_memory WHERE pet_id=?", Integer.class, petId)).isEqualTo(memoryBefore);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pet_care_interaction WHERE pet_id=?", Integer.class, petId)).isEqualTo(careBefore);
        assertThat(jdbc.queryForObject("SELECT version FROM pet_state WHERE pet_id=?", Integer.class, petId)).isEqualTo(versionBefore);
    }

    private RealitySnapshot reality(String outing, String phase) {
        String location = jdbc.queryForObject("SELECT current_location FROM pet_state WHERE pet_id=?", String.class, petId);
        String action = jdbc.queryForObject("SELECT current_action FROM pet_state WHERE pet_id=?", String.class, petId);
        LocalDateTime expected = jdbc.query("SELECT state_expected_end_at FROM pet_state WHERE pet_id=?",
            (rs, row) -> rs.getTimestamp(1) == null ? null : rs.getTimestamp(1).toLocalDateTime(), petId).getFirst();
        return new RealitySnapshot(petId, petNo, "团子", "CAT", "{}", location, action, 50,
            false, outing, expected, null, phase, "NONE".equals(outing), "NEW_COMPANION", now,
            ZoneId.of("Asia/Shanghai"), java.util.Map.of("location", Freshness.REALTIME,
                "activeEvent", Freshness.RECENT));
    }
}
