package com.virtualaipet.relationship;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.virtualaipet.api.ApiException;
import com.virtualaipet.care.PetCareService;
import com.virtualaipet.service.PetService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Real MySQL proof for unique-key, locking, seen and ownership behavior. */
@SpringBootTest(properties = {
    "virtual-pet.ai.mode=template",
    "virtual-pet.push.enabled=false",
    "virtual-pet.push.dispatcher-enabled=false",
    "virtual-pet.analytics.aggregation-enabled=false"
})
@EnabledIfSystemProperty(named = "preference.mysql.it", matches = "true")
class PetPreferenceInsightMySqlIT {
    @Autowired JdbcTemplate jdbc;
    @Autowired PetPreferenceInsightService insights;
    @Autowired RelationshipCoreService relationship;
    @Autowired PetCareService care;
    @Autowired PetService pets;

    private long petId;
    private String petNo;
    private long otherPetId;
    private String otherPetNo;
    private final LocalDateTime now = LocalDateTime.of(2026, 8, 9, 18, 0);

    @BeforeEach
    void seed() {
        String suffix = String.valueOf(System.nanoTime());
        petNo = "PET_PREF_" + suffix;
        otherPetNo = "PET_PREF_OTHER_" + suffix;
        petId = seedPet("OWNER_" + suffix, petNo, now.minusDays(35));
        otherPetId = seedPet("OTHER_" + suffix, otherPetNo, now.minusDays(2));
    }

    @Test
    void validCareEvidenceFormsOneLikeAndOneDiscovery() {
        insertCare("play-1", "PLAY", now.minusDays(1).withHour(9), true, "NEED_MATCHED", "FRESH", "PLAYFUL");
        insertCare("play-2", "PLAY", now.minusDays(1).withHour(10), true, "NEED_MATCHED", "FAMILIAR", "PLAYFUL");
        insights.evaluateCarePreference(petId, "PLAY", now.minusDays(1).withHour(10));
        assertThat(preferenceLevel("PLAY")).isEqualTo("NEUTRAL");

        insertCare("play-3", "PLAY", now.withHour(18), true, "NEED_MATCHED", "FRESH", "PLAYFUL");
        insights.evaluateCarePreference(petId, "PLAY", now);
        insights.evaluateCarePreference(petId, "PLAY", now);

        assertThat(preferenceLevel("PLAY")).isEqualTo("LIKE");
        assertThat(count("SELECT COUNT(*) FROM pet_self_preference WHERE pet_id=? AND subject_code='PLAY'", petId)).isOne();
        assertThat(count("SELECT COUNT(*) FROM pet_relationship_milestone WHERE pet_id=? AND milestone_type='FIRST_STABLE_PREFERENCE'", petId)).isOne();
    }

    @Test
    void transientRefusalsNeverFormDislike() {
        insertCare("tired", "PLAY", now, false, "ACTION_NOT_ALLOWED", "FRESH", "TIRED");
        insertCare("saturated", "PLAY", now.plusMinutes(1), false, "SATURATED", "SATURATED", "SATURATED");
        insights.evaluateCarePreference(petId, "PLAY", now.plusMinutes(1));

        assertThat(count("SELECT COUNT(*) FROM pet_self_preference WHERE pet_id=?", petId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM pet_self_preference WHERE pet_id=? AND preference_level='DISLIKE'", petId)).isZero();
    }

    @Test
    void requestIdAndTwentyConcurrentEvaluationsRemainIdempotent() throws Exception {
        insertCare("same-request", "KEEP_COMPANY", now.minusDays(1).withHour(9), true, "NEED_MATCHED", "FRESH", "RELAXED");
        assertThatThrownBy(() -> insertCare("same-request", "KEEP_COMPANY", now.minusDays(1).withHour(10), true,
            "NEED_MATCHED", "FRESH", "RELAXED")).isInstanceOf(DuplicateKeyException.class);
        insertCare("company-2", "KEEP_COMPANY", now.minusDays(1).withHour(10), true, "NEED_MATCHED", "FAMILIAR", "RELAXED");
        insertCare("company-3", "KEEP_COMPANY", now.withHour(18), true, "NEED_MATCHED", "FRESH", "RELAXED");

        try (var executor = Executors.newFixedThreadPool(20)) {
            List<Callable<Void>> work = new ArrayList<>();
            for (int index = 0; index < 20; index++) {
                work.add(() -> { insights.evaluateCarePreference(petId, "KEEP_COMPANY", now); return null; });
            }
            for (var result : executor.invokeAll(work)) result.get();
        }

        assertThat(count("SELECT COUNT(*) FROM pet_self_preference WHERE pet_id=? AND subject_code='KEEP_COMPANY'", petId)).isOne();
        assertThat(count("SELECT COUNT(*) FROM pet_relationship_milestone WHERE pet_id=? AND dedup_key=?", petId,
            "PET_PREF:" + petId + ":CARE_ACTION:KEEP_COMPANY:LIKE")).isOne();
        assertThat(jdbc.queryForObject("SELECT evidence_count FROM pet_self_preference WHERE pet_id=? AND subject_code='KEEP_COMPANY'",
            Integer.class, petId)).isEqualTo(3);
    }

    @Test
    void touchReusesCanonicalPreferenceWithoutCreatingSecondFact() {
        jdbc.update("INSERT INTO pet_touch_preference(pet_id,region_code,base_affinity,learned_affinity,interaction_count,positive_interaction_count,habit_stage) VALUES (?,'CHEEK',64,4,12,9,'PREFERRED')", petId);

        insights.revealTouchPreference(petId, "CHEEK", now);
        insights.revealTouchPreference(petId, "CHEEK", now);

        assertThat(count("SELECT COUNT(*) FROM pet_self_preference WHERE pet_id=? AND dimension='TOUCH'", petId)).isZero();
        assertThat(insights.revealedPreferences(petNo)).extracting(PetPreferenceInsightService.PreferenceView::text)
            .containsExactly("被摸脸颊");
        assertThat(count("SELECT COUNT(*) FROM pet_relationship_milestone WHERE pet_id=? AND dedup_key=?", petId,
            "PET_PREF:" + petId + ":TOUCH:CHEEK:LIKE")).isOne();
        assertThat(jdbc.queryForObject("SELECT source_type FROM pet_relationship_milestone WHERE pet_id=? AND dedup_key=?",
            String.class, petId, "PET_PREF:" + petId + ":TOUCH:CHEEK:LIKE"))
            .isEqualTo("PET_TOUCH_PREFERENCE");
        assertThat(jdbc.queryForObject("SELECT source_id FROM pet_relationship_milestone WHERE pet_id=? AND dedup_key=?",
            Long.class, petId, "PET_PREF:" + petId + ":TOUCH:CHEEK:LIKE"))
            .isEqualTo(petId);
        assertThat(jdbc.queryForObject("SELECT target_type FROM pet_relationship_milestone WHERE pet_id=? AND dedup_key=?",
            String.class, petId, "PET_PREF:" + petId + ":TOUCH:CHEEK:LIKE"))
            .isEqualTo("PET_PREFERENCES");
    }

    @Test
    void stageChangesAndTogetherMilestonesAreDeduplicated() {
        insights.recordRelationshipStageChange(petId, "NEW_COMPANION", "NEW_COMPANION", now, "CHAT", 1L);
        assertThat(count("SELECT COUNT(*) FROM pet_relationship_milestone WHERE pet_id=?", petId)).isZero();
        insights.recordRelationshipStageChange(petId, "NEW_COMPANION", "FAMILIAR_COMPANION", now, "CHAT", 2L);
        insights.recordRelationshipStageChange(petId, "NEW_COMPANION", "FAMILIAR_COMPANION", now, "CHAT", 2L);
        insights.ensureCompanionMilestones(petNo);
        insights.ensureCompanionMilestones(petNo);

        assertThat(count("SELECT COUNT(*) FROM pet_relationship_milestone WHERE pet_id=? AND milestone_type='RELATIONSHIP_STAGE_CHANGED'", petId)).isOne();
        assertThat(count("SELECT COUNT(*) FROM pet_relationship_milestone WHERE pet_id=? AND milestone_type IN ('TOGETHER_7_DAYS','TOGETHER_30_DAYS')", petId)).isEqualTo(2);
    }

    @Test
    void latestReturnsOnlyUnseenByPriorityAndSeenIsIdempotent() {
        insertCare("play-a", "PLAY", now.minusDays(1).withHour(9), true, "NEED_MATCHED", "FRESH", "PLAYFUL");
        insertCare("play-b", "PLAY", now.minusDays(1).withHour(10), true, "NEED_MATCHED", "FRESH", "PLAYFUL");
        insertCare("play-c", "PLAY", now.withHour(18), true, "NEED_MATCHED", "FRESH", "PLAYFUL");
        insights.evaluateCarePreference(petId, "PLAY", now);
        insights.recordRelationshipStageChange(petId, "NEW_COMPANION", "FAMILIAR_COMPANION", now.plusMinutes(1), "CHAT", 2L);

        var first = insights.latestUnseen(petNo);
        assertThat(first.insightType()).isEqualTo("RELATIONSHIP_CHANGE");
        assertThat(first.sourceType()).isEqualTo("PET_RELATIONSHIP_STATE");
        assertThat(first.sourceId()).isEqualTo(petId);
        insights.markSeen(petNo, first.id());
        LocalDateTime seenAt = jdbc.queryForObject("SELECT seen_at FROM pet_relationship_milestone WHERE id=?",
            LocalDateTime.class, first.id());
        insights.markSeen(petNo, first.id());
        assertThat(jdbc.queryForObject("SELECT seen_at FROM pet_relationship_milestone WHERE id=?",
            LocalDateTime.class, first.id())).isEqualTo(seenAt);

        var second = insights.latestUnseen(petNo);
        assertThat(second.id()).isNotEqualTo(first.id());
    }

    @Test
    void anotherPetCannotSeeOrMarkOwnersInsight() {
        insights.recordRelationshipStageChange(petId, "NEW_COMPANION", "FAMILIAR_COMPANION", now, "CHAT", 2L);
        long insightId = jdbc.queryForObject("SELECT id FROM pet_relationship_milestone WHERE pet_id=?", Long.class, petId);

        assertThatThrownBy(() -> insights.markSeen(otherPetNo, insightId)).isInstanceOf(ApiException.class);
        assertThat(jdbc.queryForObject("SELECT seen_at FROM pet_relationship_milestone WHERE id=?", LocalDateTime.class, insightId)).isNull();
        assertThat(count("SELECT COUNT(*) FROM pet_relationship_milestone WHERE pet_id=?", otherPetId)).isZero();
    }

    @Test
    void realTouchHabitPreferenceRelationshipAndStoryKeepFourSeparateSemantics() {
        for (int index = 0; index < 12; index++) {
            String requestId = "head-" + index;
            assertThat(relationship.touch(petNo, requestId, "HEAD", "STROKE", 700).accepted()).isTrue();
            jdbc.update("UPDATE pet_touch_interaction SET occurred_at=? WHERE pet_id=? AND request_id=?",
                now.minusDays(4L - index / 3), petId, requestId);
        }

        assertThat(jdbc.queryForObject("SELECT habit_stage FROM pet_touch_preference WHERE pet_id=? AND region_code='HEAD'",
            String.class, petId)).isEqualTo("PREFERRED");
        long memoryId = jdbc.queryForObject("SELECT id FROM pet_memory WHERE pet_id=? AND memory_type='INTERACTION_HABIT' AND subject='TOUCH_HEAD'",
            Long.class, petId);
        assertThat(jdbc.queryForObject("SELECT message_type FROM pet_chat_message WHERE pet_id=? AND request_id='TOUCH_HABIT:HEAD:PREFERRED'",
            String.class, petId)).isEqualTo("INTERACTION_HABIT");
        assertThat(jdbc.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.insightType')) FROM pet_chat_message WHERE pet_id=? AND request_id='TOUCH_HABIT:HEAD:PREFERRED'",
            String.class, petId)).isEqualTo("INTERACTION_HABIT");
        assertThat(jdbc.queryForObject("SELECT CAST(JSON_EXTRACT(structured_metadata_json,'$.sourceId') AS UNSIGNED) FROM pet_chat_message WHERE pet_id=? AND request_id='TOUCH_HABIT:HEAD:PREFERRED'",
            Long.class, petId)).isEqualTo(memoryId);
        assertThat(jdbc.queryForObject("SELECT content FROM pet_chat_message WHERE pet_id=? AND request_id='TOUCH_HABIT:HEAD:PREFERRED'",
            String.class, petId)).contains("习惯").doesNotContain("喜欢");
        assertThat(count("SELECT COUNT(*) FROM pet_relationship_milestone WHERE pet_id=? AND milestone_type='FIRST_STABLE_PREFERENCE'", petId)).isOne();
        assertThat(count("SELECT COUNT(*) FROM pet_relationship_milestone WHERE pet_id=? AND milestone_type='RELATIONSHIP_STAGE_CHANGED'", petId)).isOne();

        long definitionId = jdbc.queryForObject("SELECT id FROM event_definition WHERE event_id='D01_FOREST_BLUE_LIGHT' AND version=1",
            Long.class);
        jdbc.update("""
            INSERT INTO pet_event_record
              (pet_id,event_definition_id,event_id,event_version,chapter_id,status,idempotency_key,completed_at)
            VALUES (?,?, 'D01_FOREST_BLUE_LIGHT',1,'CHAPTER_01','COMPLETED',?,?)
            """, petId, definitionId, "P0_STORY:" + petId, now);
        long eventId = jdbc.queryForObject("SELECT id FROM pet_event_record WHERE idempotency_key=?", Long.class,
            "P0_STORY:" + petId);
        long sessionId = jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE pet_id=? ORDER BY id DESC LIMIT 1",
            Long.class, petId);
        jdbc.update("""
            INSERT INTO pet_chat_message
              (session_id,pet_id,request_id,related_event_record_id,role,content,message_type,structured_metadata_json,model_name,created_at)
            VALUES (?,?,?,?,'PET','树林里的经历已经有结果了。','PROACTIVE',JSON_OBJECT('source','EVENT_RETURN'),'template',?)
            """, sessionId, petId, "P0_STORY_MESSAGE:" + petId, eventId, now);

        var story = pets.chatHistory(petNo, 50, null).messages().stream()
            .filter(message -> "STORY_EVENT".equals(message.insightType()))
            .filter(message -> Long.valueOf(eventId).equals(message.sourceId())).findFirst().orElseThrow();
        assertThat(story.insightType()).isEqualTo("STORY_EVENT");
        assertThat(story.sourceType()).isEqualTo("PET_EVENT_RECORD");
        assertThat(story.navigationTarget().type()).isEqualTo("HISTORICAL_EVENT");
    }

    @Test
    void waitingEventKeepsRestingCareAvailableAndCareDoesNotAdvanceStory() {
        long definitionId = jdbc.queryForObject(
            "SELECT id FROM event_definition WHERE event_id='D01_FOREST_BLUE_LIGHT' AND version=1",
            Long.class);
        jdbc.update("UPDATE pet_state SET current_status='PREPARING_OUTING',current_location='LAKE_HOUSE',current_action='IDLE',mood=50,state_expected_end_at=? WHERE pet_id=?",
            now.plusHours(4), petId);
        jdbc.update("""
            INSERT INTO pet_event_record
              (pet_id,event_definition_id,event_id,event_version,chapter_id,chapter_cycle,status,
               trigger_time,choice_deadline_at,structured_result_json,idempotency_key)
            VALUES (?,?,'D01_FOREST_BLUE_LIGHT',1,'CHAPTER_01',1,'WAITING_USER_CHOICE',?,?,
                    JSON_OBJECT('phase','AWAITING_OUTING_ADVICE'),'CARE_EVENT_DECOUPLING')
            """, petId, definitionId, now, now.plusHours(4));
        long eventId = jdbc.queryForObject(
            "SELECT id FROM pet_event_record WHERE pet_id=? AND idempotency_key='CARE_EVENT_DECOUPLING'",
            Long.class, petId);

        var petState = pets.state(petNo);
        assertThat(petState.location()).isEqualTo("LAKE_HOUSE");
        assertThat(petState.status()).isEqualTo("RESTING");
        assertThat(petState.pendingDecision().eventRecordId()).isEqualTo(eventId);
        assertThat(petState.displayState().title()).isEqualTo("正在休息");
        assertThat(petState.displayState().expectedReturnText()).isNull();
        jdbc.update("""
            INSERT INTO pet_care_state(pet_id,current_need,next_refresh_at)
            VALUES (?,'TIRED',?)
            ON DUPLICATE KEY UPDATE current_need='TIRED',next_refresh_at=VALUES(next_refresh_at),resolved_at=NULL
            """, petId, now.plusHours(3));

        var state = care.state(petNo);
        assertThat(state.careAvailable()).isTrue();
        assertThat(state.currentNeed()).isEqualTo("TIRED");
        assertThat(state.availableActions()).contains("TOUCH_HEAD", "TOUCH_CHEEK", "KEEP_COMPANY")
            .doesNotContain("PLAY");

        var company = care.act(petNo, "waiting-company-" + petId, "KEEP_COMPANY");
        var touch = care.act(petNo, "waiting-touch-" + petId, "TOUCH_HEAD");
        assertThat(company.resultCode()).isNotEqualTo("ACTION_NOT_ALLOWED");
        assertThat(touch.resultCode()).isNotEqualTo("ACTION_NOT_ALLOWED");
        assertThat(company.emotionAfter()).isEqualTo("CALM");
        assertThat(jdbc.queryForObject("SELECT status FROM pet_event_record WHERE id=?", String.class, eventId))
            .isEqualTo("WAITING_USER_CHOICE");
        assertThat(jdbc.queryForObject("SELECT current_status FROM pet_state WHERE pet_id=?", String.class, petId))
            .isEqualTo("RESTING");
    }

    private long seedPet(String device, String no, LocalDateTime birth) {
        jdbc.update("INSERT INTO `user`(user_no,auth_type,device_id,timezone) VALUES (?,'DEVICE',?,'Asia/Shanghai')",
            "USR_" + device, device);
        long userId = jdbc.queryForObject("SELECT id FROM `user` WHERE device_id=?", Long.class, device);
        jdbc.update("INSERT INTO pet(user_id,pet_no,species,name,birth_time) VALUES (?,?,'CAT','小灰',?)", userId, no, birth);
        long id = jdbc.queryForObject("SELECT id FROM pet WHERE pet_no=?", Long.class, no);
        jdbc.update("INSERT INTO pet_state(pet_id,current_status,current_location,current_action,personality_json,state_started_at,last_advance_time) VALUES (?,'HOME_IDLE','LAKE_HOUSE','IDLE',CAST('{}' AS JSON),?,?)", id, now, now);
        return id;
    }

    private void insertCare(String requestId, String action, LocalDateTime at, boolean effective,
                            String result, String repeat, String reaction) {
        jdbc.update("""
            INSERT INTO pet_care_interaction
              (pet_id,request_id,action_type,result_code,reaction_code,repeat_stage,response_text,
               need_before,need_after,emotion_after,effective,cooldown_until,occurred_at)
            VALUES (?,?,?,?,?,?,'test','WANTS_PLAY','NONE','CALM',?,?,?)
            """, petId, requestId, action, result, reaction, repeat, effective, at.plusMinutes(5), at);
    }

    private String preferenceLevel(String subject) {
        return jdbc.queryForObject("SELECT preference_level FROM pet_self_preference WHERE pet_id=? AND subject_code=?",
            String.class, petId, subject);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }
}
