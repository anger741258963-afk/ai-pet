package com.virtualaipet.safety;

import com.virtualaipet.api.ApiException;
import com.virtualaipet.api.ApiModels.SafetyFeedbackRequest;
import com.virtualaipet.api.ApiModels.SafetyFeedbackView;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SafetyFeedbackService {
    private final JdbcTemplate jdbc;

    public SafetyFeedbackService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public SafetyFeedbackView create(long userId, SafetyFeedbackRequest request) {
        Audit audit = jdbc.query("""
            SELECT a.feedback_token,a.request_id,a.decision,a.categories,a.reason_code,a.content_hash,
                   a.masked_excerpt,a.provider_checked,p.pet_no
            FROM content_safety_audit a
            LEFT JOIN pet p ON p.id=a.pet_id
            WHERE a.feedback_token=? AND a.user_id=?
            """, (rs, n) -> new Audit(rs.getString("feedback_token"), rs.getString("request_id"),
                rs.getString("decision"), rs.getString("categories"), rs.getString("reason_code"),
                rs.getString("content_hash"), rs.getString("masked_excerpt"), rs.getBoolean("provider_checked"),
                rs.getString("pet_no")), request.safetyAuditId(), userId).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SAFETY_AUDIT_NOT_FOUND", "安全反馈记录不存在"));
        if (request.requestId() != null && !request.requestId().isBlank()
            && audit.requestId() != null && !request.requestId().equals(audit.requestId())) {
            throw new ApiException(HttpStatus.CONFLICT, "SAFETY_FEEDBACK_REQUEST_MISMATCH", "安全反馈与原请求不匹配");
        }
        String type = request.feedbackType() == null || request.feedbackType().isBlank()
            ? "FALSE_POSITIVE" : request.feedbackType().trim().toUpperCase();
        String existing = existing(userId, audit.auditId(), type);
        if (existing != null) return new SafetyFeedbackView(true, existing);
        String feedbackNo = "SFB_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase();
        try {
            jdbc.update("""
                INSERT INTO chat_safety_feedback
                  (feedback_no,user_id,pet_no,safety_audit_id,request_id,feedback_type,source,
                   original_decision,original_categories,rule_version,provider,content_hash,
                   masked_excerpt,user_comment,review_status)
                VALUES (?,?,?,?,?,?,?,?,?,'LOCAL_RULES_V1',?,?,?,?,'PENDING')
                """, feedbackNo, userId, audit.petNo(), audit.auditId(), audit.requestId(), type,
                request.source() == null ? "CHAT" : request.source().trim().toUpperCase(), audit.decision(),
                audit.categories(), audit.providerChecked() ? "SAFETY_PROVIDER" : "LOCAL_RULES",
                audit.contentHash(), truncate(audit.maskedExcerpt(), 128), truncate(request.userComment(), 256));
            jdbc.update("""
                UPDATE content_safety_audit SET false_positive_reported=1,feedback_at=NOW(3)
                WHERE feedback_token=? AND user_id=?
                """, audit.auditId(), userId);
            return new SafetyFeedbackView(true, feedbackNo);
        } catch (DuplicateKeyException duplicate) {
            return new SafetyFeedbackView(true, existing(userId, audit.auditId(), type));
        }
    }

    private String existing(long userId, String auditId, String type) {
        return jdbc.query("""
            SELECT feedback_no FROM chat_safety_feedback
            WHERE user_id=? AND safety_audit_id=? AND feedback_type=?
            """, (rs, n) -> rs.getString(1), userId, auditId, type).stream().findFirst().orElse(null);
    }

    private String truncate(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private record Audit(String auditId, String requestId, String decision, String categories,
                         String reasonCode, String contentHash, String maskedExcerpt,
                         boolean providerChecked, String petNo) {}
}
