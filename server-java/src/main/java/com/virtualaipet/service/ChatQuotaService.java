package com.virtualaipet.service;

import com.virtualaipet.api.ApiException;
import com.virtualaipet.api.ApiModels.ChatPolicyView;
import com.virtualaipet.chat.ChatPlanPolicy;
import com.virtualaipet.safety.SafetyTextNormalizer;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ChatQuotaService {
    private final JdbcTemplate jdbc;
    private final ChatPolicyCatalog catalog;

    public ChatQuotaService(JdbcTemplate jdbc, ChatPolicyCatalog catalog) {
        this.jdbc = jdbc;
        this.catalog = catalog;
    }

    public ChatPlanPolicy plan(long userId) {
        String code = jdbc.query("""
            SELECT plan_code FROM user_chat_plan
            WHERE user_id=? AND status='ACTIVE'
              AND (expires_at IS NULL OR expires_at>NOW(3))
            ORDER BY updated_at DESC,id DESC LIMIT 1
            """, (rs, n) -> rs.getString(1), userId).stream().findFirst().orElse("FREE");
        return catalog.policy(code);
    }

    public ChatPlanPolicy defaultPlan() {
        return catalog.policy("FREE");
    }

    public void validateMessage(long userId, String message) {
        ChatPlanPolicy plan = plan(userId);
        if (SafetyTextNormalizer.codePoints(message == null ? "" : message.trim()) > plan.maxMessageCodePoints()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CHAT_MESSAGE_TOO_LONG",
                "消息最多 " + plan.maxMessageCodePoints() + " 个字，请缩短后再发送");
        }
    }

    public void reserve(long userId, long petId, String petNo, LocalDate businessDate, String requestId) {
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("Quota requestId is required");
        }
        jdbc.queryForObject("SELECT id FROM pet WHERE id=? FOR UPDATE", Long.class, petId);
        ChatPlanPolicy plan = plan(userId);
        String existing = jdbc.query("SELECT usage_status FROM chat_usage_record WHERE pet_id=? AND request_id=?",
            (rs, n) -> rs.getString(1), petId, requestId).stream().findFirst().orElse(null);
        if ("CONSUMED".equals(existing)) return;
        if ("RESERVED".equals(existing)) {
            throw new ApiException(HttpStatus.CONFLICT, "CHAT_REQUEST_IN_PROGRESS", "这条消息还在处理中，请稍等");
        }
        Integer occupied = jdbc.queryForObject("""
            SELECT COUNT(*) FROM chat_usage_record
            WHERE pet_id=? AND biz_date=? AND usage_status IN ('RESERVED','CONSUMED')
            """, Integer.class, petId, businessDate);
        if (occupied != null && occupied >= plan.dailyLimit()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "CHAT_DAILY_LIMIT_REACHED",
                "今天的聊天次数已经用完，明天再来和它聊聊吧。");
        }
        if ("RELEASED".equals(existing)) {
            jdbc.update("""
                UPDATE chat_usage_record
                SET biz_date=?,usage_type='EFFECTIVE_REPLY',consumed=0,usage_status='RESERVED',
                    plan_code=?,consumed_at=NULL
                WHERE pet_id=? AND request_id=? AND usage_status='RELEASED'
                """, businessDate, plan.planCode(), petId, requestId);
            return;
        }
        try {
            jdbc.update("""
                INSERT INTO chat_usage_record
                  (user_id,pet_id,pet_no,biz_date,request_id,usage_type,consumed,usage_status,plan_code)
                VALUES (?,?,?,?,?,'EFFECTIVE_REPLY',0,'RESERVED',?)
                """, userId, petId, petNo, businessDate, requestId, plan.planCode());
        } catch (DuplicateKeyException duplicate) {
            throw new ApiException(HttpStatus.CONFLICT, "CHAT_REQUEST_IN_PROGRESS", "这条消息还在处理中，请稍等");
        }
    }

    public ChatPolicyView consume(long userId, long petId, String petNo, LocalDate businessDate,
                                  String requestId, ZoneId zoneId) {
        int changed = jdbc.update("""
            UPDATE chat_usage_record SET consumed=1,usage_status='CONSUMED',consumed_at=NOW(3)
            WHERE pet_id=? AND request_id=? AND usage_status='RESERVED'
            """, petId, requestId);
        if (changed == 1) {
            jdbc.update("""
                INSERT INTO ai_usage_daily(user_id,pet_id,biz_date,chat_message_count)
                VALUES (?,?,?,1)
                ON DUPLICATE KEY UPDATE chat_message_count=chat_message_count+1,updated_at=NOW(3)
                """, userId, petId, businessDate);
        }
        return view(userId, petId, petNo, businessDate, zoneId);
    }

    public void release(long petId, String requestId) {
        if (requestId == null) return;
        jdbc.update("""
            UPDATE chat_usage_record SET consumed=0,usage_status='RELEASED'
            WHERE pet_id=? AND request_id=? AND usage_status='RESERVED'
            """, petId, requestId);
    }

    public ChatPolicyView view(long userId, long petId, String petNo, LocalDate businessDate, ZoneId zoneId) {
        ChatPlanPolicy plan = plan(userId);
        Integer usedValue = jdbc.queryForObject("""
            SELECT COUNT(*) FROM chat_usage_record
            WHERE pet_id=? AND biz_date=? AND consumed=1 AND usage_status='CONSUMED'
            """, Integer.class, petId, businessDate);
        Integer occupiedValue = jdbc.queryForObject("""
            SELECT COUNT(*) FROM chat_usage_record
            WHERE pet_id=? AND biz_date=? AND usage_status IN ('RESERVED','CONSUMED')
            """, Integer.class, petId, businessDate);
        int used = usedValue == null ? 0 : usedValue;
        int occupied = occupiedValue == null ? used : occupiedValue;
        int remaining = Math.max(0, plan.dailyLimit() - used);
        OffsetDateTime resetAt = businessDate.plusDays(1).atStartOfDay(zoneId).toOffsetDateTime();
        return new ChatPolicyView(plan.planCode(), plan.maxMessageCodePoints(), plan.dailyLimit(), used,
            remaining, resetAt, occupied < plan.dailyLimit(), plan.maxHistoryMessages(), plan.maxOutputCodePoints());
    }
}
