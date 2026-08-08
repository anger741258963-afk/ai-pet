package com.virtualaipet.time;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AppClock {
    private final Clock systemClock;
    private final boolean devOverrideEnabled;
    private final AtomicReference<Instant> overrideInstant = new AtomicReference<>();

    @Autowired
    public AppClock(@Value("${virtual-pet.dev-clock.enabled:false}") boolean devOverrideEnabled) {
        this(Clock.systemUTC(), devOverrideEnabled);
    }

    public AppClock(Clock systemClock, boolean devOverrideEnabled) {
        this.systemClock = systemClock;
        this.devOverrideEnabled = devOverrideEnabled;
    }

    public LocalDateTime now(ZoneId zoneId) {
        return LocalDateTime.ofInstant(currentInstant(), zoneId);
    }

    public LocalDate today(ZoneId zoneId) {
        return now(zoneId).toLocalDate();
    }

    public Instant currentInstant() {
        Instant overridden = overrideInstant.get();
        return overridden == null ? systemClock.instant() : overridden;
    }

    public void setDevOverride(ZonedDateTime dateTime) {
        if (!devOverrideEnabled) {
            throw new IllegalStateException("Dev clock override is disabled");
        }
        overrideInstant.set(dateTime.toInstant());
    }

    public void resetDevOverride() {
        if (!devOverrideEnabled) {
            throw new IllegalStateException("Dev clock override is disabled");
        }
        overrideInstant.set(null);
    }
}
