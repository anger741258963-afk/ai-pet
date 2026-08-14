package com.virtualaipet.story.engine;

import static com.virtualaipet.api.ApiModels.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Instance-level route. A Generic failure is propagated and is never converted to Legacy. */
@Service
public class StoryExecutionRouter {
    private static final Logger log = LoggerFactory.getLogger(StoryExecutionRouter.class);
    private final GenericStoryEngine generic;
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;
    private final LegacyStoryAdapterRegistry legacy;
    private final Set<String> migratedCodes;
    private final boolean legacyFallbackEnabled;

    @Autowired
    public StoryExecutionRouter(GenericStoryEngine generic, ObjectMapper json, JdbcTemplate jdbc,
                                LegacyStoryAdapterRegistry legacy,
                                @Value("${story.engine.migrated-codes:D01_FOREST_BLUE_LIGHT,D02_INJURED_XIAOLING,D03_XIAOLING_DEPARTURE,D04_BLUE_THREAD_INVESTIGATION}") String migratedCodes,
                                @Value("${story.engine.legacy-fallback-enabled:true}") boolean legacyFallbackEnabled) {
        this.generic = generic; this.json = json; this.jdbc = jdbc; this.legacy = legacy;
        this.migratedCodes = Arrays.stream(migratedCodes.split(",")).map(String::trim).filter(value -> !value.isEmpty()).collect(Collectors.toUnmodifiableSet());
        this.legacyFallbackEnabled = legacyFallbackEnabled;
    }

    /** Compatibility constructor for isolated route unit tests. */
    StoryExecutionRouter(GenericStoryEngine generic, ObjectMapper json, String migratedCodes, boolean legacyFallbackEnabled) {
        this(generic, json, null, null, migratedCodes, legacyFallbackEnabled);
    }

    public boolean shouldCreateGeneric(String storyCode) {
        return migratedCodes.contains(storyCode) && generic.definitionForNewInstance(storyCode).isPresent();
    }

    public boolean isGenericInstance(String storyCode, String resultJson) {
        JsonNode root = read(resultJson);
        String engine = root.path("engineType").asText();
        int version = root.path("definitionVersion").asInt(0);
        return version > 0 && (engine.isBlank() || "GENERIC".equals(engine))
            && (root.path("storyCode").asText().isBlank() || storyCode.equals(root.path("storyCode").asText()));
    }

    public boolean mayUseLegacy(String storyCode, String resultJson) {
        JsonNode root = read(resultJson);
        return legacyFallbackEnabled && root.path("engineType").asText().isBlank()
            && root.path("definitionVersion").asInt(0) == 0;
    }

    @Transactional
    public void triggerAvailableStories(StoryExecutionContext context, LocalDateTime now) { triggerOrAdvance(context, now); }

    @Transactional
    public void triggerOrAdvance(StoryExecutionContext context, LocalDateTime now) {
        Route route = activeRoute(context.petId());
        if (route == null) {
            generic.triggerOrAdvance(context, now);
            logRoute(context, currentRoute(context.petId()), "CREATE_OR_NOOP");
            return;
        }
        normalizeWaitingPetState(context.petId(), route);
        if (route.generic()) {
            normalizeGeneric(route);
            generic.triggerOrAdvance(context, now);
            logRoute(context, currentRoute(context.petId()), "GENERIC_ADVANCE");
            return;
        }
        requireLegacyAllowed(route);
        legacy.require(route.storyCode()).triggerOrAdvance(context, now);
        logRoute(context, currentRoute(context.petId()), "LEGACY_ADVANCE");
    }

    @Transactional
    public GenericStoryEngine.AdviceResult applyAdvice(StoryExecutionContext context, long sourceMessageId,
                                                        String message, LocalDateTime now) {
        Route route = activeRoute(context.petId());
        if (route == null || !"WAITING_USER_CHOICE".equals(route.status())) return null;
        GenericStoryEngine.AdviceResult result;
        if (route.generic()) {
            normalizeGeneric(route);
            result = generic.applyAdvice(context, sourceMessageId, message, now);
            logRoute(context, currentRoute(context.petId()), result == null ? "GENERIC_ADVICE_IGNORED" : "GENERIC_ADVICE_APPLIED");
        } else {
            requireLegacyAllowed(route);
            result = legacy.require(route.storyCode()).applyAdvice(context, sourceMessageId, message, now);
            logRoute(context, currentRoute(context.petId()), result == null ? "LEGACY_ADVICE_IGNORED" : "LEGACY_ADVICE_APPLIED");
        }
        return result;
    }

    @Transactional public void advancePhase(StoryExecutionContext context, LocalDateTime now) { triggerOrAdvance(context, now); }
    @Transactional public void settle(StoryExecutionContext context, LocalDateTime now) { triggerOrAdvance(context, now); }

    public boolean isPendingAdvice(long petId, String message) {
        Route route = activeRoute(petId);
        if (route == null || !"WAITING_USER_CHOICE".equals(route.status())) return false;
        if (route.generic()) return generic.isPendingAdvice(petId, message);
        requireLegacyAllowed(route);
        return legacy.require(route.storyCode()).isPendingAdvice(petId, message);
    }

    public PendingDecisionView pendingDecision(long petId, String species) {
        Route route = activeRoute(petId);
        if (route == null) return null;
        if (route.generic()) return generic.pendingDecision(petId, species);
        requireLegacyAllowed(route);
        return legacy.require(route.storyCode()).pendingDecision(petId, species);
    }

    /** Event-detail choices must come from the same bound generic definition used for execution. */
    public List<EventOption> actionableOptions(long petId, long eventRecordId) {
        return generic.actionableOptions(petId, eventRecordId);
    }

    public DisplayStateView displayState(long petId) {
        Route route = activeRoute(petId);
        if (route == null) return null;
        if (route.generic()) return generic.displayState(petId);
        requireLegacyAllowed(route);
        return legacy.require(route.storyCode()).displayState(petId);
    }

    public Optional<GenericStoryEngine.FactReply> factReply(long petId, String message) {
        Optional<GenericStoryEngine.FactReply> value = generic.factReply(petId, message);
        if (value.isPresent()) return value;
        if (!legacyFallbackEnabled) return Optional.empty();
        for (String code : List.of(GenericStoryEngine.D04, GenericStoryEngine.D03, GenericStoryEngine.D02, GenericStoryEngine.D01)) {
            if (!hasLegacyInstance(petId, code)) continue;
            value = legacy.require(code).factReply(petId, message);
            if (value.isPresent()) return value;
        }
        return Optional.empty();
    }

    public Optional<GenericStoryEngine.StoryInstance> getCurrentStory(long petId) {
        return generic.getCurrentStory(petId);
    }

    public Optional<GenericStoryEngine.StoryInstance> getStoryResult(long petId, long eventRecordId) {
        return generic.getStoryResult(petId, eventRecordId);
    }

    public GenericStoryEngine.ReturnMessage latestEventReturn(long petId) { return generic.latestEventReturn(petId); }
    @Transactional public boolean closeReturnedHome(long petId, LocalDateTime now) { return generic.closeReturnedHome(petId, now); }

    private Route activeRoute(long petId) {
        requireJdbc();
        return jdbc.query("SELECT id,event_id,status,CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE pet_id=? AND event_id IN (?,?,?,?) AND status IN ('PENDING','WAITING_USER_CHOICE','EXECUTING') ORDER BY id DESC LIMIT 1",
            this::mapRoute, petId, GenericStoryEngine.D01, GenericStoryEngine.D02, GenericStoryEngine.D03, GenericStoryEngine.D04).stream().findFirst().orElse(null);
    }

    private Route currentRoute(long petId) {
        requireJdbc();
        return jdbc.query("SELECT id,event_id,status,CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE pet_id=? AND event_id IN (?,?,?,?) ORDER BY id DESC LIMIT 1",
            this::mapRoute, petId, GenericStoryEngine.D01, GenericStoryEngine.D02, GenericStoryEngine.D03, GenericStoryEngine.D04).stream().findFirst().orElse(null);
    }

    private Route mapRoute(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        JsonNode root = read(rs.getString(4));
        String engine = root.path("engineType").asText();
        int version = root.path("definitionVersion").asInt(0);
        if (!engine.isBlank() && !"GENERIC".equals(engine) && !"LEGACY".equals(engine)) {
            throw new IllegalStateException("Unknown story engineType " + engine + " for event " + rs.getLong(1));
        }
        return new Route(rs.getLong(1), rs.getString(2), rs.getString(3), root.path("phase").asText(), engine, version, rs.getString(4));
    }

    private void normalizeGeneric(Route route) {
        if (!route.engineType().isBlank()) return;
        jdbc.update("UPDATE pet_event_record SET structured_result_json=JSON_SET(COALESCE(structured_result_json,JSON_OBJECT()),'$.engineType','GENERIC','$.storyCode',?) WHERE id=? AND JSON_EXTRACT(structured_result_json,'$.definitionVersion') IS NOT NULL",
            route.storyCode(), route.eventRecordId());
    }

    /** Repairs the former event-derived state without changing the event lifecycle. */
    private void normalizeWaitingPetState(long petId, Route route) {
        if (!"WAITING_USER_CHOICE".equals(route.status())) return;
        jdbc.update("UPDATE pet_state SET current_status='RESTING',version=version+1 WHERE pet_id=? AND current_status='PREPARING_OUTING'",
            petId);
    }

    private void requireLegacyAllowed(Route route) {
        if (!legacyFallbackEnabled || !route.engineType().isBlank() || route.definitionVersion() > 0) {
            throw new IllegalStateException("Legacy route rejected bound instance " + route.eventRecordId());
        }
        if ("COMPLETED".equals(route.status())) throw new IllegalStateException("Legacy cannot re-execute completed instance " + route.eventRecordId());
    }

    private boolean hasLegacyInstance(long petId, String code) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id=? AND event_id=? AND JSON_EXTRACT(structured_result_json,'$.engineType') IS NULL AND JSON_EXTRACT(structured_result_json,'$.definitionVersion') IS NULL",
            Integer.class, petId, code);
        return count != null && count > 0;
    }

    private void logRoute(StoryExecutionContext context, Route route, String result) {
        if (route == null) {
            log.info("storyEngineRoute storyCode=NONE eventRecordId=0 engineType=NONE definitionVersion=0 phase=NONE userId={} petNo={} routeResult={}", context.userId(), context.petNo(), result);
            return;
        }
        log.info("storyEngineRoute storyCode={} eventRecordId={} engineType={} definitionVersion={} phase={} userId={} petNo={} routeResult={}",
            route.storyCode(), route.eventRecordId(), route.generic() ? "GENERIC" : "LEGACY", route.definitionVersion(), route.phase(), context.userId(), context.petNo(), result);
    }

    private JsonNode read(String value) { try { return json.readTree(value == null ? "{}" : value); } catch (Exception exception) { throw new IllegalStateException("Invalid story instance JSON", exception); } }
    private void requireJdbc() { if (jdbc == null) throw new IllegalStateException("Router persistence is unavailable in isolated test"); }

    private record Route(long eventRecordId, String storyCode, String status, String phase,
                         String engineType, int definitionVersion, String resultJson) {
        boolean generic() { return definitionVersion > 0 && (engineType.isBlank() || "GENERIC".equals(engineType)); }
    }
}
