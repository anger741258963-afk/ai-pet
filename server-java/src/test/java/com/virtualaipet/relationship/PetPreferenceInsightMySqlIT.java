package com.virtualaipet.relationship;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.virtualaipet.api.ApiException;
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
        assertThat(first.type()).isEqualTo("RELATIONSHIP_CHANGED");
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
