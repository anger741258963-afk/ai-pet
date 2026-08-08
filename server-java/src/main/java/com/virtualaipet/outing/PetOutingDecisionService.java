package com.virtualaipet.outing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

@Service
public class PetOutingDecisionService {
    private final ObjectMapper json;

    public PetOutingDecisionService(ObjectMapper json) {
        this.json = json;
    }

    public PetOutingDecision decide(String personalityJson, int energy, int mood, OutingAdviceType adviceType) {
        int curiosity = personalityValue(personalityJson, "CURIOSITY", 50);
        int courage = personalityValue(personalityJson, "COURAGE", 50);
        int caution = personalityValue(personalityJson, "CAUTION", 50);

        if (energy <= 20) return stayHome();
        if (adviceType == OutingAdviceType.STAY_HOME) {
            if (curiosity >= 80 && courage >= 75 && energy >= 60) return carefulObserve();
            return stayHome();
        }
        if (adviceType == OutingAdviceType.EXPLORE_CAREFULLY || adviceType == OutingAdviceType.RETURN_EARLY) {
            return carefulObserve();
        }
        if (curiosity >= 70 && courage >= 60 && energy >= 60 && caution <= 65 && mood >= 35) {
            return new PetOutingDecision(OutingDecision.DEEP_EXPLORE, "DEEP_EXPLORE");
        }
        if (energy >= 35) return carefulObserve();
        return stayHome();
    }

    private PetOutingDecision carefulObserve() {
        return new PetOutingDecision(OutingDecision.CAREFUL_OBSERVE, "CAREFUL_OBSERVE");
    }

    private PetOutingDecision stayHome() {
        return new PetOutingDecision(OutingDecision.STAY_HOME, "STAY_HOME");
    }

    private int personalityValue(String personalityJson, String key, int fallback) {
        if (personalityJson == null || personalityJson.isBlank()) return fallback;
        try {
            JsonNode node = json.readTree(personalityJson);
            return node.path(key).asInt(fallback);
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
