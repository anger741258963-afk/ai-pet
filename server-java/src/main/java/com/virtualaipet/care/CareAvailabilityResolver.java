package com.virtualaipet.care;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/** Maps persisted pet state to a read-only care availability explanation. */
final class CareAvailabilityResolver {
    private CareAvailabilityResolver() {}

    record Availability(boolean careAvailable, String unavailableReason,
                        OffsetDateTime expectedReturnAt, String returnTimeStatus) {
        static Availability available() {
            return new Availability(true, null, null, "NOT_APPLICABLE");
        }
    }

    static Availability resolve(String status, LocalDateTime behaviorUntil,
                                LocalDateTime now, ZoneId userZone) {
        String value = status == null ? "" : status.trim().toUpperCase();
        if ("OUTING".equals(value) || "EXPLORING".equals(value) || "NORMAL_OUTING".equals(value)) {
            if (behaviorUntil != null && behaviorUntil.isAfter(now)) {
                return new Availability(false, "PET_OUTING",
                    behaviorUntil.atZone(userZone).toOffsetDateTime(), "ESTIMATED");
            }
            return new Availability(false, "PET_OUTING", null, "UNKNOWN");
        }
        if ("PREPARING_OUTING".equals(value)) {
            return new Availability(false, "EVENT_LOCKED", null, "NOT_APPLICABLE");
        }
        return Availability.available();
    }
}
