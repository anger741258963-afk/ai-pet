package com.virtualaipet.service;

import com.virtualaipet.api.ApiModels.SceneView;
import com.virtualaipet.time.AppClock;
import java.time.LocalTime;
import java.time.ZoneId;
import org.springframework.stereotype.Service;

/** Rules-owned scene semantics; clients only map this protocol to local assets. */
@Service
public class PetSceneResolver {
    public enum SceneFamily {
        LAKE_HOUSE,
        MIST_FOREST,
        SLEEP_CORNER
    }

    public enum SceneTimePeriod {
        MORNING,
        DAY,
        SUNSET,
        NIGHT
    }

    private final AppClock clock;

    public PetSceneResolver(AppClock clock) {
        this.clock = clock;
    }

    public SceneView resolve(String location, String action, String timezone) {
        return resolve(location, action, timezone, null);
    }

    public SceneView resolve(String location, String action, String timezone, String lastTrustedLocation) {
        String trustedLocation = knownLocation(location) ? location : lastTrustedLocation;
        SceneFamily family = isForest(trustedLocation)
                ? SceneFamily.MIST_FOREST
                : isHome(trustedLocation) && isSleeping(action)
                ? SceneFamily.SLEEP_CORNER
                : SceneFamily.LAKE_HOUSE;
        ZoneId zone;
        try {
            zone = ZoneId.of(timezone == null || timezone.isBlank() ? "Asia/Shanghai" : timezone);
        } catch (Exception ignored) {
            zone = ZoneId.of("Asia/Shanghai");
        }
        LocalTime now = clock.now(zone).toLocalTime();
        SceneTimePeriod period = now.isBefore(LocalTime.of(5, 0))
                ? SceneTimePeriod.NIGHT
                : now.isBefore(LocalTime.of(9, 0))
                ? SceneTimePeriod.MORNING
                : now.isBefore(LocalTime.of(17, 0))
                ? SceneTimePeriod.DAY
                : now.isBefore(LocalTime.of(20, 0)) ? SceneTimePeriod.SUNSET : SceneTimePeriod.NIGHT;
        return new SceneView(family.name(), period.name(), 1);
    }

    private boolean isForest(String location) {
        return location != null
                && (location.equals("MIST_FOREST")
                || location.equals("MIST_FOREST_EDGE")
                || location.equals("MIST_FOREST_INNER_PATH")
                || location.equals("FOREST")
                || location.equals("FOREST_EDGE"));
    }

    private boolean isHome(String location) {
        return location == null
                || location.isBlank()
                || location.equals("LAKE_HOUSE")
                || location.equals("LAKE_HOUSE_OUTSIDE");
    }

    private boolean knownLocation(String location) {
        return isForest(location) || isHome(location);
    }

    private boolean isSleeping(String action) {
        return "SLEEP".equals(action) || "SLEEPING".equals(action);
    }
}
