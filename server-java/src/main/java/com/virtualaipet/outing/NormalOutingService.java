package com.virtualaipet.outing;

import com.virtualaipet.api.ApiException;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Server-owned, short daily outing. Story outings deliberately remain OUTING. */
@Service
public class NormalOutingService {
    public static final String STATUS = "NORMAL_OUTING";
    public static final int DURATION_SECONDS = 60;
    private final JdbcTemplate jdbc;

    public NormalOutingService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int durationSeconds() { return DURATION_SECONDS; }

    public void start(long petId, LocalDateTime now) {
        completeIfDue(petId, now);
        int updated = jdbc.update("""
            UPDATE pet_state
            SET current_status = 'NORMAL_OUTING', current_location = 'NEIGHBORHOOD', current_action = 'WALK',
                state_started_at = ?, state_expected_end_at = DATE_ADD(?, INTERVAL ? SECOND),
                last_advance_time = ?, version = version + 1
            WHERE pet_id = ? AND current_status IN ('HOME_IDLE', 'HOME_IDLE_AFTER_EVENT')
            """, now, now, DURATION_SECONDS, now, petId);
        if (updated == 0) {
            Integer active = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pet_state WHERE pet_id=? AND current_status='NORMAL_OUTING'",
                Integer.class, petId);
            if (active != null && active > 0) return;
            throw new ApiException(HttpStatus.CONFLICT, "宠物当前正在处理别的事情，暂时不能外出");
        }
    }

    /** Safe to call on every server read: no Flutter timer is needed for return. */
    public boolean completeIfDue(long petId, LocalDateTime now) {
        return jdbc.update("""
            UPDATE pet_state
            SET current_status = 'HOME_IDLE', current_location = 'LAKE_HOUSE', current_action = 'IDLE',
                state_started_at = ?, state_expected_end_at = NULL, last_advance_time = ?, version = version + 1
            WHERE pet_id = ? AND current_status = 'NORMAL_OUTING'
              AND state_expected_end_at IS NOT NULL AND state_expected_end_at <= ?
            """, now, now, petId, now) == 1;
    }

    /** Idempotently returns only a normal outing; story progression is never cancelled. */
    public boolean recall(long petId, LocalDateTime now) {
        completeIfDue(petId, now);
        return jdbc.update("""
            UPDATE pet_state
            SET current_status = 'HOME_IDLE', current_location = 'LAKE_HOUSE', current_action = 'IDLE',
                state_started_at = ?, state_expected_end_at = NULL, last_advance_time = ?, version = version + 1
            WHERE pet_id = ? AND current_status = 'NORMAL_OUTING'
            """, now, now, petId) == 1;
    }
}
