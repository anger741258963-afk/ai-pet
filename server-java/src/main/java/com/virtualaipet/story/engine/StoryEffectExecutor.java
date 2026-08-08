package com.virtualaipet.story.engine;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;
import org.springframework.stereotype.Service;

/** Executes only named domain effects through a supplied persistence port. */
@Service
public class StoryEffectExecutor {
    private static final Set<String> ALLOWED = Set.of("UPDATE_PET_STATE", "UPDATE_PET_LOCATION", "UPSERT_NPC_RELATION", "APPEND_FACT", "CREATE_PET_ADVICE", "EXPIRE_PET_ADVICE", "CREATE_PET_EXPERIENCE", "CREATE_ACTIVE_MESSAGE", "CREATE_DIARY", "COMPLETE_EVENT");

    public void execute(JsonNode effects, EffectPort port) {
        for (JsonNode effect : effects.path("effects")) {
            String name = effect.path("effect").asText();
            if (!ALLOWED.contains(name)) throw new IllegalArgumentException("Unsupported controlled story effect: " + name);
            switch (name) {
                case "UPDATE_PET_STATE" -> port.updatePetState(effect);
                case "UPDATE_PET_LOCATION" -> port.updatePetLocation(effect);
                case "UPSERT_NPC_RELATION" -> port.upsertNpcRelation(effect);
                case "APPEND_FACT" -> port.appendFact(effect);
                case "CREATE_PET_ADVICE" -> port.createPetAdvice(effect);
                case "EXPIRE_PET_ADVICE" -> port.expirePetAdvice(effect);
                case "CREATE_PET_EXPERIENCE" -> port.createPetExperience(effect);
                case "CREATE_ACTIVE_MESSAGE" -> port.createActiveMessage(effect);
                case "CREATE_DIARY" -> port.createDiary(effect);
                case "COMPLETE_EVENT" -> port.completeEvent(effect);
                default -> throw new IllegalStateException("Validated effect was not mapped: " + name);
            }
        }
    }

    /** Domain code owns these operations; definitions never receive a repository or JDBC handle. */
    public interface EffectPort {
        void updatePetState(JsonNode config); void updatePetLocation(JsonNode config); void upsertNpcRelation(JsonNode config);
        void appendFact(JsonNode config); void createPetAdvice(JsonNode config); void expirePetAdvice(JsonNode config);
        void createPetExperience(JsonNode config); void createActiveMessage(JsonNode config); void createDiary(JsonNode config);
        void completeEvent(JsonNode config);
    }
}
