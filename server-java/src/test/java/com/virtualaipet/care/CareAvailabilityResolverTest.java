package com.virtualaipet.care;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class CareAvailabilityResolverTest {
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 7, 24, 8, 0);

    @Test
    void outingWithPersistedBehaviorEndReturnsEstimatedTimeInUserTimezone() {
        var result = CareAvailabilityResolver.resolve("OUTING", NOW.plusHours(1), NOW, SHANGHAI);

        assertThat(result.careAvailable()).isFalse();
        assertThat(result.unavailableReason()).isEqualTo("PET_OUTING");
        assertThat(result.returnTimeStatus()).isEqualTo("ESTIMATED");
        assertThat(result.expectedReturnAt().toString()).isEqualTo("2026-07-24T09:00+08:00");
    }

    @Test
    void normalOutingUsesTheSameUnavailableContractWithoutBeingAStoryOuting() {
        var result = CareAvailabilityResolver.resolve("NORMAL_OUTING", NOW.plusSeconds(60), NOW, SHANGHAI);

        assertThat(result.careAvailable()).isFalse();
        assertThat(result.unavailableReason()).isEqualTo("PET_OUTING");
        assertThat(result.returnTimeStatus()).isEqualTo("ESTIMATED");
    }

    @Test
    void outingWithoutPlanDoesNotInventReturnTime() {
        var result = CareAvailabilityResolver.resolve("EXPLORING", null, NOW, SHANGHAI);

        assertThat(result.expectedReturnAt()).isNull();
        assertThat(result.returnTimeStatus()).isEqualTo("UNKNOWN");
    }

    @Test
    void devClockPastPersistedEndDoesNotKeepShowingStaleEstimate() {
        var result = CareAvailabilityResolver.resolve("OUTING", NOW.plusMinutes(30), NOW.plusHours(1), SHANGHAI);

        assertThat(result.expectedReturnAt()).isNull();
        assertThat(result.returnTimeStatus()).isEqualTo("UNKNOWN");
    }

    @Test
    void onlyExplicitEventLockDisablesCareWithoutPretendingItIsAnOutingReturn() {
        var result = CareAvailabilityResolver.resolve("EVENT_LOCKED", NOW.plusHours(1), NOW, SHANGHAI);

        assertThat(result.unavailableReason()).isEqualTo("EVENT_LOCKED");
        assertThat(result.expectedReturnAt()).isNull();
        assertThat(result.returnTimeStatus()).isEqualTo("NOT_APPLICABLE");
    }

    @Test
    void legacyPreparingAndRealRestingStatesRemainAvailable() {
        assertThat(CareAvailabilityResolver.resolve("PREPARING_OUTING", NOW.plusHours(1), NOW, SHANGHAI)
            .careAvailable()).isTrue();
        assertThat(CareAvailabilityResolver.resolve("RESTING", NOW.plusHours(1), NOW, SHANGHAI)
            .careAvailable()).isTrue();
    }

    @Test
    void homeStateRestoresCareAndDoesNotExposeOutingTime() {
        var result = CareAvailabilityResolver.resolve("HOME_IDLE", NOW.plusHours(1), NOW, SHANGHAI);

        assertThat(result.careAvailable()).isTrue();
        assertThat(result.unavailableReason()).isNull();
        assertThat(result.expectedReturnAt()).isNull();
        assertThat(result.returnTimeStatus()).isEqualTo("NOT_APPLICABLE");
    }

    @Test
    void resolutionIsReadOnlyAndStableForTheSameState() {
        var first = CareAvailabilityResolver.resolve("OUTING", NOW.plusHours(1), NOW, SHANGHAI);
        var second = CareAvailabilityResolver.resolve("OUTING", NOW.plusHours(1), NOW, SHANGHAI);

        assertThat(second).isEqualTo(first);
    }
}
