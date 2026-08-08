package com.virtualaipet.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.virtualaipet.api.ApiModels.SceneView;
import com.virtualaipet.time.AppClock;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

class PetSceneResolverTest {
    @Test
    void lakeHouseUsesLakeForNonSleepingAndSleepCornerForSleeping() {
        var resolver = resolver("2026-07-19T13:00:00Z");

        assertThat(resolver.resolve("LAKE_HOUSE", "OBSERVE", "Asia/Shanghai").family())
                .isEqualTo("LAKE_HOUSE");
        assertThat(resolver.resolve("LAKE_HOUSE_OUTSIDE", "SLEEP", "Asia/Shanghai").family())
                .isEqualTo("SLEEP_CORNER");
        assertThat(resolver.resolve("LAKE_HOUSE", "SLEEPING", "Asia/Shanghai").family())
                .isEqualTo("SLEEP_CORNER");
    }

    @Test
    void forestLocationAlwaysWinsOverSleepingAction() {
        var resolver = resolver("2026-07-19T13:00:00Z");

        assertThat(resolver.resolve("MIST_FOREST_EDGE", "SLEEP", "Asia/Shanghai").family())
                .isEqualTo("MIST_FOREST");
        assertThat(resolver.resolve("MIST_FOREST_INNER_PATH", "SLEEPING", "Asia/Shanghai").family())
                .isEqualTo("MIST_FOREST");
        assertThat(resolver.resolve("FOREST_EDGE", "REST", "Asia/Shanghai").family())
                .isEqualTo("MIST_FOREST");
    }

    @Test
    void unknownLocationUsesTrustedLocationThenLakeHouseFallback() {
        var resolver = resolver("2026-07-19T13:00:00Z");

        assertThat(resolver.resolve("UNKNOWN", "REST", "Asia/Shanghai", "FOREST_EDGE").family())
                .isEqualTo("MIST_FOREST");
        assertThat(resolver.resolve("UNKNOWN", "REST", "Asia/Shanghai", "UNKNOWN_AGAIN").family())
                .isEqualTo("LAKE_HOUSE");
        assertThat(resolver.resolve("UNKNOWN", "REST", "Asia/Shanghai").family())
                .isEqualTo("LAKE_HOUSE");
    }

    @Test
    void timePeriodBoundariesUseSavedIanaTimezoneAndCrossMidnightCorrectly() {
        assertPeriod("2026-07-19T20:59:00Z", "NIGHT"); // 04:59 Asia/Shanghai
        assertPeriod("2026-07-19T21:00:00Z", "MORNING"); // 05:00
        assertPeriod("2026-07-19T00:59:00Z", "MORNING"); // 08:59
        assertPeriod("2026-07-19T01:00:00Z", "DAY"); // 09:00
        assertPeriod("2026-07-19T08:59:00Z", "DAY"); // 16:59
        assertPeriod("2026-07-19T09:00:00Z", "SUNSET"); // 17:00
        assertPeriod("2026-07-19T11:59:00Z", "SUNSET"); // 19:59
        assertPeriod("2026-07-19T12:00:00Z", "NIGHT"); // 20:00

        var resolver = resolver("2026-07-19T21:00:00Z");
        assertThat(resolver.resolve("LAKE_HOUSE", "IDLE", "America/Los_Angeles").timePeriod())
                .isEqualTo("DAY");
        assertThat(resolver.resolve("LAKE_HOUSE", "IDLE", "not/a-zone").timePeriod())
                .isEqualTo("MORNING");
    }

    @Test
    void devClockOverrideAndDtoProtocolAreUsed() {
        var clock = new AppClock(Clock.fixed(Instant.parse("2026-07-19T12:00:00Z"), ZoneOffset.UTC), true);
        clock.setDevOverride(ZonedDateTime.parse("2026-07-19T17:00:00+08:00[Asia/Shanghai]"));
        SceneView scene = new PetSceneResolver(clock).resolve("LAKE_HOUSE", "IDLE", "Asia/Shanghai");

        assertThat(scene.family()).isEqualTo("LAKE_HOUSE");
        assertThat(scene.timePeriod()).isEqualTo("SUNSET");
        assertThat(scene.version()).isEqualTo(1);
    }

    private void assertPeriod(String instant, String expected) {
        assertThat(resolver(instant).resolve("LAKE_HOUSE", "IDLE", "Asia/Shanghai").timePeriod())
                .isEqualTo(expected);
    }

    private PetSceneResolver resolver(String instant) {
        return new PetSceneResolver(new AppClock(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC), false));
    }
}
