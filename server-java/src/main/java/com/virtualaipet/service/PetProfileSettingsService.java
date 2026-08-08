package com.virtualaipet.service;

import com.virtualaipet.chat.ChatIntent;
import java.time.LocalDateTime;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;

/** Rules-owned pet profile mutations proposed in chat and confirmed before persistence. */
final class PetProfileSettingsService {
    private final JdbcTemplate jdbc;

    PetProfileSettingsService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    Decision resolve(long petId, String currentGender, String rawMessage, long sourceMessageId, LocalDateTime now) {
        String text = normalize(rawMessage);
        if (isGenderQuery(text)) return query(currentGender);
        if (isCancel(text)) return cancel(petId, now);
        if (isConfirm(text)) return confirm(petId, currentGender, now);
        String proposed = assignment(text);
        return proposed == null ? null : propose(petId, proposed, sourceMessageId, now);
    }

    private Decision query(String gender) {
        return switch (gender == null ? "UNSPECIFIED" : gender) {
            case "MALE" -> new Decision(ChatIntent.PET_GENDER_QUERY, "我是男孩子呀，你之前把我设成弟弟了。", null, "GENDER_QUERY");
            case "FEMALE" -> new Decision(ChatIntent.PET_GENDER_QUERY, "我是女孩子呀，你之前把我设成妹妹了。", null, "GENDER_QUERY");
            default -> new Decision(ChatIntent.PET_GENDER_QUERY, "你还没有给我设定呢。想让我做弟弟、妹妹，还是不设定？", null, "GENDER_UNSPECIFIED");
        };
    }

    private Decision propose(long petId, String gender, long sourceMessageId, LocalDateTime now) {
        jdbc.update("""
            INSERT IGNORE INTO pet_profile_change_candidate
              (pet_id,field_name,proposed_value,source_message_id,candidate_key,status,created_at)
            VALUES (?,'gender',?,?,CONCAT('GENDER:',?),'PENDING',?)
            """, petId, gender, sourceMessageId, sourceMessageId, now);
        String role = "MALE".equals(gender) ? "弟弟" : "妹妹";
        return new Decision(ChatIntent.PET_GENDER_ASSIGNMENT,
            "好呀，那以后我就是" + role + "啦。要这样记下来吗？",
            "PROFILE_GENDER_CONFIRM:" + gender, "GENDER_CANDIDATE_CREATED");
    }

    private Decision confirm(long petId, String currentGender, LocalDateTime now) {
        Candidate candidate = jdbc.query("""
            SELECT id,proposed_value FROM pet_profile_change_candidate
            WHERE pet_id=? AND field_name='gender' AND status='PENDING' ORDER BY id DESC LIMIT 1
            """, (rs, row) -> new Candidate(rs.getLong(1), rs.getString(2)), petId).stream().findFirst().orElse(null);
        if (candidate == null) {
            return new Decision(ChatIntent.PET_GENDER_CONFIRM,
                "现在没有一项等待确认的性别设定。", null, "GENDER_CONFIRM_NONE");
        }
        jdbc.update("UPDATE pet SET gender=? WHERE id=?", candidate.gender(), petId);
        jdbc.update("UPDATE pet_profile_change_candidate SET status='CONFIRMED',resolved_at=? WHERE id=? AND status='PENDING'",
            now, candidate.id());
        String role = "MALE".equals(candidate.gender()) ? "弟弟" : "妹妹";
        return new Decision(ChatIntent.PET_GENDER_CONFIRM,
            "记下来啦。以后我就是" + role + "。", null,
            candidate.gender().equals(currentGender) ? "GENDER_CONFIRM_IDEMPOTENT" : "GENDER_CONFIRMED");
    }

    private Decision cancel(long petId, LocalDateTime now) {
        int updated = jdbc.update("""
            UPDATE pet_profile_change_candidate SET status='CANCELLED',resolved_at=?
            WHERE pet_id=? AND field_name='gender' AND status='PENDING'
            """, now, petId);
        return new Decision(ChatIntent.PET_GENDER_CANCEL,
            updated > 0 ? "好，那这次先不设置，我会保持还没设定。" : "好，我不会修改现在的性别设定。",
            null, updated > 0 ? "GENDER_CANCELLED" : "GENDER_CANCEL_NONE");
    }

    private boolean isGenderQuery(String text) {
        return contains(text, "弟弟还是妹妹", "男生还是女生", "什么性别", "性别是什么", "是男生吗", "是女生吗");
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

    record Decision(ChatIntent intent, String reply, String suggestedAction, String reason) { }
    private record Candidate(long id, String gender) { }
}
