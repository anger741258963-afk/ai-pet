package com.virtualaipet.safety;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

@Service
public class SafetyAuditService {
    private static final Logger log = LoggerFactory.getLogger(SafetyAuditService.class);
    private final JdbcTemplate jdbc;
    private final int retentionDays;

    public SafetyAuditService(JdbcTemplate jdbc,
                              @Value("${virtual-pet.chat.safety.audit-retention-days:90}") int retentionDays) {
        this.jdbc = jdbc; this.retentionDays = Math.max(1, retentionDays);
    }

    public String record(Long userId, Long petId, String requestId, SafetyDirection direction,
                         SafetyResult result, String content) {
        String token = "SAF_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase();
        try {
            jdbc.update("""
                INSERT INTO content_safety_audit
                  (feedback_token,user_id,pet_id,request_id,direction,decision,categories,reason_code,
                   content_hash,masked_excerpt,provider_checked,created_at,expires_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
                """, token, userId, petId, requestId, direction.name(), result.decision().name(),
                result.categories().stream().map(Enum::name).sorted().reduce((a,b) -> a + "," + b).orElse(""),
                result.reasonCode(), hash(content), mask(content), result.providerChecked(), LocalDateTime.now(),
                LocalDateTime.now().plusDays(retentionDays));
        } catch (Exception exception) {
            log.warn("Safety audit write failed decision={} reason={} requestId={}", result.decision(), result.reasonCode(), requestId);
        }
        return token;
    }

    public void feedback(long userId, String token) {
        int changed = jdbc.update("UPDATE content_safety_audit SET false_positive_reported=1,feedback_at=NOW(3) WHERE feedback_token=? AND user_id=?", token, userId);
        if (changed != 1) throw new com.virtualaipet.api.ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "安全反馈不存在");
    }

    private String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((value == null ? "" : value).getBytes(StandardCharsets.UTF_8))); }
        catch (Exception ignored) { return "HASH_UNAVAILABLE"; }
    }

    private String mask(String value) {
        if (value == null || value.isBlank()) return "";
        return "MASKED_" + SafetyTextNormalizer.codePoints(value) + "_CODEPOINTS";
    }
}
