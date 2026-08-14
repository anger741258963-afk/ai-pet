package com.virtualaipet.relationship;

import com.virtualaipet.api.ApiException;
import com.virtualaipet.time.AppClock;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Server-owned preference formation and low-frequency relationship insight ledger.
 * Existing care/touch rows are the evidence; this service never asks a provider
 * to create or change a fact.
 */
@Service
public class PetPreferenceInsightService {
    static final int MIN_POSITIVE_EVIDENCE = 3;
    static final int MIN_EVIDENCE_PERIODS = 2;

    private final JdbcTemplate jdbc;
    private final AppClock clock;

    public PetPreferenceInsightService(JdbcTemplate jdbc, AppClock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Called only after the canonical care interaction was inserted. */
    @Transactional
    public void evaluateCarePreference(long petId, String rawAction, LocalDateTime now) {
        String action = normalize(rawAction);
        if (!supportsSelfPreference(action)) return;
        // One stable root lock gives every application instance the same lock
        // order before candidate insertion. The unique keys remain the final
        // duplicate guard, while this prevents first-write insert/select
        // deadlocks for concurrent valid interactions on the same pet.
        jdbc.queryForObject("SELECT id FROM pet WHERE id=? FOR UPDATE", Long.class, petId);
        Evidence evidence = jdbc.query("""
            SELECT COUNT(*) evidence_count,
                   COUNT(DISTINCT CONCAT(DATE(occurred_at),':',
                     CASE WHEN HOUR(occurred_at)<12 THEN 'MORNING'
                          WHEN HOUR(occurred_at)<18 THEN 'AFTERNOON' ELSE 'EVENING' END)) period_count,
                   MIN(occurred_at) first_evidence_at,MAX(occurred_at) last_evidence_at
            FROM pet_care_interaction
            WHERE pet_id=? AND action_type=? AND effective=1
              AND result_code='NEED_MATCHED'
              AND repeat_stage<>'SATURATED'
              AND reaction_code NOT IN ('TIRED','SATURATED','ALREADY_SATISFIED','SLEEPY','SENSITIVE')
            """, (rs, row) -> new Evidence(rs.getInt("evidence_count"), rs.getInt("period_count"),
            time(rs.getTimestamp("first_evidence_at")), time(rs.getTimestamp("last_evidence_at"))), petId, action).getFirst();
        if (evidence.count() == 0) return;

        String factKey = "PET_PREF:" + petId + ":CARE_ACTION:" + action;
        jdbc.update("""
            INSERT IGNORE INTO pet_self_preference
              (pet_id,dimension,subject_code,dedup_key)
            VALUES (?,'CARE_ACTION',?,?)
            """, petId, action, factKey);
        Preference row = jdbc.query("""
            SELECT id,preference_level,revealed_at FROM pet_self_preference
            WHERE pet_id=? AND dimension='CARE_ACTION' AND subject_code=? FOR UPDATE
            """, (rs, index) -> new Preference(rs.getLong(1), rs.getString(2), time(rs.getTimestamp(3))),
            petId, action).getFirst();
        boolean formLike = stableLikeEligible(evidence.count(), evidence.periods());
        String nextLevel = formLike || "LIKE".equals(row.level()) ? "LIKE" : "NEUTRAL";
        LocalDateTime revealedAt = row.revealedAt() != null ? row.revealedAt() : formLike ? now : null;
        jdbc.update("""
            UPDATE pet_self_preference
            SET preference_level=?,score=?,evidence_count=?,positive_evidence_count=?,
                negative_evidence_count=0,evidence_period_count=?,first_evidence_at=?,last_evidence_at=?,
                revealed_at=?,version=version+1
            WHERE id=?
            """, nextLevel, Math.min(100, evidence.count() * 25), evidence.count(), evidence.count(),
            evidence.periods(), evidence.firstAt(), evidence.lastAt(), revealedAt, row.id());
        if (row.revealedAt() == null && formLike) {
            createPreferenceMilestone(petId, "CARE_ACTION", action, row.id(), now);
        }
    }

    /** TOUCH remains in pet_touch_preference; only the insight ledger is shared. */
    @Transactional
    public void revealTouchPreference(long petId, String rawRegion, LocalDateTime now) {
        String region = normalize(rawRegion);
        TouchEvidence evidence = jdbc.query("""
            SELECT habit_stage,base_affinity+learned_affinity affinity,positive_interaction_count
            FROM pet_touch_preference WHERE pet_id=? AND region_code=? FOR UPDATE
            """, (rs, row) -> new TouchEvidence(rs.getString(1), rs.getInt(2), rs.getInt(3)),
            petId, region).stream().findFirst().orElse(null);
        if (evidence == null || !"PREFERRED".equals(evidence.stage())
            || evidence.affinity() < 58 || evidence.positiveCount() < MIN_POSITIVE_EVIDENCE) return;
        // pet_touch_preference has a composite (pet_id, region_code) key. The
        // owning pet id is therefore the stable numeric source id exposed by
        // the DTO; the region remains the canonical subject of this fact.
        createPreferenceMilestone(petId, "TOUCH", region, petId, now);
    }

    @Transactional
    public void recordRelationshipStageChange(long petId, String before, String after,
                                              LocalDateTime now, String sourceType, Long sourceId) {
        if (!stageChanged(before, after)) return;
        String petName = petName(petId);
        String key = "REL_STAGE:" + petId + ":" + before + ":" + after;
        jdbc.update("""
            INSERT IGNORE INTO pet_relationship_milestone
              (pet_id,milestone_type,relationship_stage_before,relationship_stage_after,title,display_text,
               occurred_at,source_type,source_id,target_type,dedup_key)
            VALUES (?,'RELATIONSHIP_STAGE_CHANGED',?,?,?,?,?, ?,?,'RELATIONSHIP_GROWTH',?)
            """, petId, before, after, "你们好像更熟悉彼此了。",
            petName + relationshipChangeText(after), now, sourceType, sourceId, key);
        fillTargetId(key);
    }

    /** Lazily creates only milestones provable from the persisted adoption time. */
    @Transactional
    public void ensureCompanionMilestones(String petNo) {
        Pet pet = pet(petNo);
        LocalDate today = clock.today(pet.zone());
        long days = Math.max(1, ChronoUnit.DAYS.between(pet.birthAt().toLocalDate(), today) + 1);
        if (days >= 7) createTogetherMilestone(pet, 7);
        if (days >= 30) createTogetherMilestone(pet, 30);
    }

    public List<PreferenceView> revealedPreferences(String petNo) {
        Pet pet = pet(petNo);
        List<PreferenceView> result = new ArrayList<>();
        result.addAll(jdbc.query("""
            SELECT id,preference_level,subject_code FROM pet_self_preference
            WHERE pet_id=? AND revealed_at IS NOT NULL AND preference_level IN ('LIKE','DISLIKE')
            ORDER BY revealed_at ASC,id ASC
            """, (rs, row) -> new PreferenceView(rs.getLong(1), rs.getString(2),
            preferenceDisplay("CARE_ACTION", rs.getString(3), rs.getString(2))), pet.id()));
        result.addAll(jdbc.query("""
            SELECT NULL id,'LIKE' preference_level,region_code FROM pet_touch_preference
            WHERE pet_id=? AND habit_stage='PREFERRED'
              AND base_affinity+learned_affinity>=58 AND positive_interaction_count>=?
            ORDER BY updated_at ASC,region_code ASC
            """, (rs, row) -> new PreferenceView(null, rs.getString(2),
            preferenceDisplay("TOUCH", rs.getString(3), rs.getString(2))), pet.id(), MIN_POSITIVE_EVIDENCE));
        return result.stream().filter(value -> value.text() != null).toList();
    }

    @Transactional
    public InsightView latestUnseen(String petNo) {
        ensureCompanionMilestones(petNo);
        Pet pet = pet(petNo);
        return jdbc.query("""
            SELECT id,pet_id,milestone_type,title,display_text,source_type,source_id,
                   target_type,target_id,occurred_at
            FROM pet_relationship_milestone
            WHERE pet_id=? AND seen_at IS NULL
            ORDER BY CASE milestone_type
                WHEN 'RELATIONSHIP_STAGE_CHANGED' THEN 300
                WHEN 'FIRST_STABLE_PREFERENCE' THEN 200
                WHEN 'FIRST_STABLE_INTERACTION_HABIT' THEN 200
                ELSE 100 END DESC,
              occurred_at DESC,id DESC LIMIT 1
            """, (rs, row) -> insightView(rs.getLong("id"), rs.getLong("pet_id"),
            rs.getString("milestone_type"), rs.getString("title"), rs.getString("display_text"),
            rs.getString("source_type"), rs.getObject("source_id", Long.class),
            rs.getString("target_type"), rs.getObject("target_id", Long.class),
            rs.getTimestamp("occurred_at").toLocalDateTime()), pet.id()).stream().findFirst().orElse(null);
    }

    @Transactional
    public InsightView markSeen(String petNo, long insightId) {
        Pet pet = pet(petNo);
        InsightView existing = insight(pet.id(), insightId);
        jdbc.update("""
            UPDATE pet_relationship_milestone
            SET seen_at=COALESCE(seen_at,?) WHERE id=? AND pet_id=?
            """, clock.now(pet.zone()), insightId, pet.id());
        return existing;
    }

    /** Bounded labels only; never exposes scores or candidates to the provider. */
    public Map<String, String> promptFacts(long petId) {
        Map<String, String> result = new LinkedHashMap<>();
        List<String> self = jdbc.query("""
            SELECT subject_code FROM pet_self_preference
            WHERE pet_id=? AND revealed_at IS NOT NULL AND preference_level='LIKE'
            ORDER BY revealed_at DESC,id DESC LIMIT 3
            """, (rs, row) -> "likes " + rs.getString(1), petId);
        List<String> touch = jdbc.query("""
            SELECT region_code FROM pet_touch_preference
            WHERE pet_id=? AND habit_stage='PREFERRED'
              AND base_affinity+learned_affinity>=58 AND positive_interaction_count>=?
            ORDER BY updated_at DESC LIMIT 2
            """, (rs, row) -> "likes TOUCH_" + rs.getString(1), petId, MIN_POSITIVE_EVIDENCE);
        List<String> values = new ArrayList<>(touch);
        values.addAll(self);
        for (int index = 0; index < Math.min(3, values.size()); index++) {
            result.put("petSelfPreference" + (index + 1), values.get(index));
        }
        return Map.copyOf(result);
    }

    static boolean stableLikeEligible(int positiveEvidence, int evidencePeriods) {
        return positiveEvidence >= MIN_POSITIVE_EVIDENCE && evidencePeriods >= MIN_EVIDENCE_PERIODS;
    }

    static boolean supportsSelfPreference(String action) {
        return "PLAY".equals(normalize(action)) || "KEEP_COMPANY".equals(normalize(action));
    }

    static boolean eligibleCareEvidence(boolean effective, String resultCode, String repeatStage,
                                        String reactionCode) {
        if (!effective || !"NEED_MATCHED".equals(normalize(resultCode))) return false;
        if ("SATURATED".equals(normalize(repeatStage))) return false;
        return !List.of("TIRED", "SATURATED", "ALREADY_SATISFIED", "SLEEPY", "SENSITIVE")
            .contains(normalize(reactionCode));
    }

    static boolean stageChanged(String before, String after) {
        return before != null && after != null && !before.equals(after);
    }

    static String relationshipStage(int bond, int trust, int familiarity) {
        int value = bond + trust + familiarity;
        return value >= 72 ? "TRUSTED_COMPANION" : value >= 24 ? "FAMILIAR_COMPANION" : "NEW_COMPANION";
    }

    static boolean togetherEligible(long companionDays, int milestoneDays) {
        return (milestoneDays == 7 || milestoneDays == 30) && companionDays >= milestoneDays;
    }

    private void createPreferenceMilestone(long petId, String dimension, String subject,
                                           Long sourceId, LocalDateTime now) {
        String key = "PET_PREF:" + petId + ":" + dimension + ":" + subject + ":LIKE";
        String petName = petName(petId);
        String sourceType = "TOUCH".equals(normalize(dimension))
            ? "PET_TOUCH_PREFERENCE" : "PET_SELF_PREFERENCE";
        jdbc.update("""
            INSERT IGNORE INTO pet_relationship_milestone
              (pet_id,milestone_type,title,display_text,occurred_at,source_type,source_id,target_type,dedup_key)
            VALUES (?,'FIRST_STABLE_PREFERENCE',?,?,?,?,?,'PET_PREFERENCES',?)
            """, petId, "关于" + petName + "的新发现",
            preferenceInsightText(subject), now, sourceType, sourceId, key);
        fillTargetId(key);
    }

    private void createTogetherMilestone(Pet pet, int days) {
        String key = "TOGETHER:" + pet.id() + ":" + days + "_DAYS";
        LocalDateTime occurredAt = pet.birthAt().plusDays(days - 1L);
        jdbc.update("""
            INSERT IGNORE INTO pet_relationship_milestone
              (pet_id,milestone_type,title,display_text,occurred_at,source_type,source_id,target_type,dedup_key)
            VALUES (?,?,?,?,?,'ADOPTION',?,'RELATIONSHIP_GROWTH',?)
            """, pet.id(), "TOGETHER_" + days + "_DAYS", "你们之间有了点变化",
            "你们已经一起生活 " + days + " 天了。", occurredAt, pet.id(), key);
        fillTargetId(key);
    }

    private void fillTargetId(String dedupKey) {
        jdbc.update("UPDATE pet_relationship_milestone SET target_id=id WHERE dedup_key=? AND target_id IS NULL", dedupKey);
    }

    private InsightView insight(long petId, long id) {
        return jdbc.query("""
            SELECT id,pet_id,milestone_type,title,display_text,source_type,source_id,
                   target_type,target_id,occurred_at
            FROM pet_relationship_milestone WHERE pet_id=? AND id=?
            """, (rs, row) -> insightView(rs.getLong("id"), rs.getLong("pet_id"),
            rs.getString("milestone_type"), rs.getString("title"), rs.getString("display_text"),
            rs.getString("source_type"), rs.getObject("source_id", Long.class),
            rs.getString("target_type"), rs.getObject("target_id", Long.class),
            rs.getTimestamp("occurred_at").toLocalDateTime()), petId, id).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "这条关系变化不存在"));
    }

    private Pet pet(String petNo) {
        return jdbc.query("""
            SELECT p.id,p.name,p.birth_time,u.timezone FROM pet p
            JOIN `user` u ON u.id=p.user_id WHERE p.pet_no=? AND p.status=1
            """, (rs, row) -> new Pet(rs.getLong(1), rs.getString(2),
            rs.getTimestamp(3).toLocalDateTime(), zone(rs.getString(4))), petNo).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "宠物不存在"));
    }

    private String petName(long petId) {
        return jdbc.query("SELECT name FROM pet WHERE id=? AND status=1", (rs, row) -> rs.getString(1), petId)
            .stream().findFirst().orElse("它");
    }

    private static String preferenceInsightText(String subject) {
        return switch (normalize(subject)) {
            case "PLAY" -> "它好像越来越喜欢和你一起玩了。";
            case "KEEP_COMPANY" -> "它越来越习惯你安静陪在旁边。";
            case "HEAD" -> "它开始喜欢你摸摸它的头顶了。";
            case "CHEEK" -> "它开始喜欢你摸摸它的脸颊了。";
            default -> "它好像慢慢形成了自己的喜好。";
        };
    }

    private static String preferenceDisplay(String dimension, String subject, String level) {
        String value = switch (normalize(dimension) + ":" + normalize(subject)) {
            case "CARE_ACTION:PLAY" -> "和你一起玩";
            case "CARE_ACTION:KEEP_COMPANY" -> "安静地陪伴";
            case "TOUCH:HEAD" -> "被摸头顶";
            case "TOUCH:CHEEK" -> "被摸脸颊";
            default -> null;
        };
        if (value == null) return null;
        return "DISLIKE".equals(normalize(level)) ? value : value;
    }

    private static String relationshipChangeText(String after) {
        return switch (normalize(after)) {
            case "TRUSTED_COMPANION" -> "现在更愿意放心地依靠你了。";
            default -> "现在比刚认识你的时候，更愿意主动靠近你。";
        };
    }

    static String insightType(String milestoneType) {
        return switch (normalize(milestoneType)) {
            case "FIRST_STABLE_PREFERENCE" -> "PET_PREFERENCE";
            case "FIRST_STABLE_INTERACTION_HABIT" -> "INTERACTION_HABIT";
            case "STORY_EVENT" -> "STORY_EVENT";
            default -> "RELATIONSHIP_CHANGE";
        };
    }

    private static InsightView insightView(long id, long petId, String milestoneType,
                                           String title, String text, String storedSourceType,
                                           Long storedSourceId, String targetType, Long targetId,
                                           LocalDateTime occurredAt) {
        String type = insightType(milestoneType);
        String sourceType = switch (type) {
            case "PET_PREFERENCE" -> switch (normalize(storedSourceType)) {
                case "TOUCH" -> "PET_TOUCH_PREFERENCE";
                case "CARE_ACTION" -> "PET_SELF_PREFERENCE";
                default -> storedSourceType;
            };
            case "INTERACTION_HABIT" -> "PET_MEMORY";
            case "RELATIONSHIP_CHANGE" -> "PET_RELATIONSHIP_STATE";
            case "STORY_EVENT" -> "PET_EVENT_RECORD";
            default -> storedSourceType;
        };
        Long sourceId = switch (type) {
            case "RELATIONSHIP_CHANGE" -> petId;
            default -> storedSourceId;
        };
        return new InsightView(id, type, sourceType, sourceId, title, text, targetType,
            targetId, occurredAt);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static LocalDateTime time(Timestamp value) { return value == null ? null : value.toLocalDateTime(); }
    private static ZoneId zone(String value) {
        try { return ZoneId.of(value == null || value.isBlank() ? "Asia/Shanghai" : value); }
        catch (Exception ignored) { return ZoneId.of("Asia/Shanghai"); }
    }

    public record PreferenceView(Long id, String level, String text) {}
    public record InsightView(long id, String insightType, String sourceType, Long sourceId,
                              String title, String text, String targetType, Long targetId,
                              LocalDateTime occurredAt) {}
    private record Evidence(int count, int periods, LocalDateTime firstAt, LocalDateTime lastAt) {}
    private record Preference(long id, String level, LocalDateTime revealedAt) {}
    private record TouchEvidence(String stage, int affinity, int positiveCount) {}
    private record Pet(long id, String name, LocalDateTime birthAt, ZoneId zone) {}
}
