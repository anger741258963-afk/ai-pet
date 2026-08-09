package com.virtualaipet.service;

import com.virtualaipet.chat.ChatIntent;
import com.virtualaipet.chat.ChatIntentDetector;
import com.virtualaipet.conversation.ConversationModels.SpeechAct;
import com.virtualaipet.conversation.ConversationUnderstandingService;
import java.time.LocalDateTime;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;

/** Rules-owned pet profile mutations proposed in chat and confirmed before persistence. */
final class PetProfileSettingsService {
    private final JdbcTemplate jdbc;
    private final ConversationUnderstandingService understanding;

    PetProfileSettingsService(JdbcTemplate jdbc, ConversationUnderstandingService understanding) {
        this.jdbc = jdbc;
        this.understanding = understanding;
    }

    PetProfileSettingsService(JdbcTemplate jdbc) {
        this(jdbc, new ConversationUnderstandingService(new ChatIntentDetector()));
    }

    Decision resolve(long petId, String currentGender, String rawMessage, long sourceMessageId, LocalDateTime now) {
        Decision decision = plan(petId, currentGender, rawMessage, sourceMessageId, now);
        apply(decision, now);
        return decision;
    }

    Decision plan(long petId, String currentGender, String rawMessage, long sourceMessageId, LocalDateTime now) {
        String text = normalize(rawMessage);
        SpeechAct speechAct = understanding.speechAct(text);
        if (isGenderQuery(text)) return query(currentGender);
        if (isCancel(text)) return speechAct == SpeechAct.QUESTION ? query(currentGender) : cancelPlan(petId);
        if (isConfirm(text)) return speechAct == SpeechAct.QUESTION ? query(currentGender) : confirmPlan(petId, currentGender);
        String proposed = assignment(text);
        return proposed == null || speechAct == SpeechAct.QUESTION ? null : proposePlan(petId, proposed, sourceMessageId);
    }

    void apply(Decision decision, LocalDateTime now) {
        if (decision == null || decision.mutation() == null) return;
        Mutation mutation = decision.mutation();
        switch (mutation.type()) {
            case "PROPOSE" -> jdbc.update("""
                INSERT IGNORE INTO pet_profile_change_candidate
                  (pet_id,field_name,proposed_value,source_message_id,candidate_key,status,created_at)
                VALUES (?,'gender',?,?,CONCAT('GENDER:',?),'PENDING',?)
                """, mutation.petId(), mutation.gender(), mutation.sourceMessageId(), mutation.sourceMessageId(), now);
            case "CONFIRM" -> {
                jdbc.update("UPDATE pet SET gender=? WHERE id=?", mutation.gender(), mutation.petId());
                jdbc.update("UPDATE pet_profile_change_candidate SET status='CONFIRMED',resolved_at=? WHERE id=? AND status='PENDING'",
                    now, mutation.candidateId());
            }
            case "CANCEL" -> jdbc.update("""
                UPDATE pet_profile_change_candidate SET status='CANCELLED',resolved_at=?
                WHERE pet_id=? AND field_name='gender' AND status='PENDING'
                """, now, mutation.petId());
            default -> throw new IllegalArgumentException("Unsupported profile mutation: " + mutation.type());
        }
    }

    private Decision query(String gender) {
        return switch (gender == null ? "UNSPECIFIED" : gender) {
            case "MALE" -> new Decision(ChatIntent.PET_GENDER_QUERY, "我是男孩子呀，你之前把我设成弟弟了。", null, "GENDER_QUERY");
            case "FEMALE" -> new Decision(ChatIntent.PET_GENDER_QUERY, "我是女孩子呀，你之前把我设成妹妹了。", null, "GENDER_QUERY");
            default -> new Decision(ChatIntent.PET_GENDER_QUERY, "你还没有给我设定呢。想让我做弟弟、妹妹，还是不设定？", null, "GENDER_UNSPECIFIED");
        };
    }

    private Decision proposePlan(long petId, String gender, long sourceMessageId) {
        String role = "MALE".equals(gender) ? "弟弟" : "妹妹";
        return new Decision(ChatIntent.PET_GENDER_ASSIGNMENT,
            "好呀，那以后我就是" + role + "啦。要这样记下来吗？",
            "PROFILE_GENDER_CONFIRM:" + gender, "GENDER_CANDIDATE_CREATED",
            new Mutation("PROPOSE", petId, sourceMessageId, null, gender));
    }

    private Decision confirmPlan(long petId, String currentGender) {
        Candidate candidate = jdbc.query("""
            SELECT id,proposed_value FROM pet_profile_change_candidate
            WHERE pet_id=? AND field_name='gender' AND status='PENDING' ORDER BY id DESC LIMIT 1
            """, (rs, row) -> new Candidate(rs.getLong(1), rs.getString(2)), petId).stream().findFirst().orElse(null);
        if (candidate == null) {
            return new Decision(ChatIntent.PET_GENDER_CONFIRM,
                "现在没有一项等待确认的性别设定。", null, "GENDER_CONFIRM_NONE");
        }
        String role = "MALE".equals(candidate.gender()) ? "弟弟" : "妹妹";
        return new Decision(ChatIntent.PET_GENDER_CONFIRM,
            "记下来啦。以后我就是" + role + "。", null,
            candidate.gender().equals(currentGender) ? "GENDER_CONFIRM_IDEMPOTENT" : "GENDER_CONFIRMED",
            new Mutation("CONFIRM", petId, null, candidate.id(), candidate.gender()));
    }

    private Decision cancelPlan(long petId) {
        Integer updated = jdbc.queryForObject("""
            SELECT COUNT(*) FROM pet_profile_change_candidate
            WHERE pet_id=? AND field_name='gender' AND status='PENDING'
            """, Integer.class, petId);
        return new Decision(ChatIntent.PET_GENDER_CANCEL,
            "好，那这次先不设置，我会保持现在的性别设定。",
            null, updated != null && updated > 0 ? "GENDER_CANCELLED" : "GENDER_CANCEL_NONE",
            new Mutation("CANCEL", petId, null, null, null));
    }

    private boolean isGenderQuery(String text) {
        return contains(text, "弟弟还是妹妹", "男生还是女生", "什么性别", "性别是什么", "是男生吗", "是女生吗",
            "是弟弟吗", "是妹妹吗", "是男孩子吗", "是女孩子吗");
    }
    private boolean isCancel(String text) { return contains(text, "不要设置性别", "先不设置", "取消性别", "不设定性别"); }
    private boolean isConfirm(String text) { return contains(text, "确认设置", "确认性别", "就这样设置"); }
    private String assignment(String text) {
        if (contains(text, "你是弟弟", "就是弟弟", "做男孩子", "做男生", "你是男孩子", "你是男生")) return "MALE";
        if (contains(text, "你是妹妹", "就是妹妹", "做女孩子", "做女生", "你是女孩子", "你是女生")) return "FEMALE";
        return null;
    }
    private boolean contains(String value, String... values) { for (String item : values) if (value.contains(item)) return true; return false; }
    private String normalize(String raw) { return raw == null ? "" : raw.replaceAll("\\s+", "").toLowerCase(Locale.ROOT); }

    record Decision(ChatIntent intent, String reply, String suggestedAction, String reason, Mutation mutation) {
        Decision(ChatIntent intent, String reply, String suggestedAction, String reason) {
            this(intent, reply, suggestedAction, reason, null);
        }
    }
    record Mutation(String type, long petId, Long sourceMessageId, Long candidateId, String gender) { }
    private record Candidate(long id, String gender) { }
}
