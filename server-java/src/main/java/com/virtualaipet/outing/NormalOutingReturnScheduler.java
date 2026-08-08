package com.virtualaipet.outing;

import com.virtualaipet.time.AppClock;
import java.time.ZoneId;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Completes short normal outings even when no client is currently polling state. */
@Component
public class NormalOutingReturnScheduler {
    private final JdbcTemplate jdbc;
    private final NormalOutingService outings;
    private final AppClock clock;

    public NormalOutingReturnScheduler(JdbcTemplate jdbc, NormalOutingService outings, AppClock clock) {
        this.jdbc = jdbc;
        this.outings = outings;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${virtual-pet.outing.return-sweep-interval-ms:5000}")
    @Transactional
    public void returnDuePets() {
        jdbc.query("""
            SELECT p.id, u.timezone
            FROM pet p JOIN pet_state s ON s.pet_id = p.id JOIN `user` u ON u.id = p.user_id
            WHERE p.status = 1 AND s.current_status = 'NORMAL_OUTING'
            """, (rs, row) -> new PetClock(rs.getLong("id"), rs.getString("timezone")))
            .forEach(pet -> outings.completeIfDue(pet.id(), clock.now(ZoneId.of(pet.timezone()))));
    }

    private record PetClock(long id, String timezone) { }
}
