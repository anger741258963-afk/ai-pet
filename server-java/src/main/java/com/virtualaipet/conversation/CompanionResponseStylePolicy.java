package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;

import com.virtualaipet.chat.GroundedReplyContext;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Expression-only policy. It never changes facts, capabilities, actions or memory decisions. */
@Component
public class CompanionResponseStylePolicy {
    public StyleGuide guide(GroundedReplyContext context) {
        return guide(context.species(), context.personality(), context.userMessage(),
            enumValue(UserNeed.class, context.groundedFacts().get("userNeed"), UserNeed.UNKNOWN),
            enumValue(EmotionSignal.class, context.groundedFacts().get("detectedEmotion"), EmotionSignal.UNKNOWN),
            enumValue(ResponseStrategy.class, context.groundedFacts().get("responseStrategy"), ResponseStrategy.CASUAL_COMPANION));
    }

    public StyleGuide guide(String species, String personality, String rawMessage, UserNeed need,
                            EmotionSignal emotion, ResponseStrategy strategy) {
        String message = normalize(rawMessage);
        boolean shortTurn = message.codePointCount(0, message.length()) <= 4
            || contains(message, "嗯", "嗯嗯", "哦", "好吧", "哈哈", "哈哈哈", "行", "好的");
        boolean boundary = contains(message, "不想聊", "不想说", "别问", "别追问", "算了", "没事");
        boolean listening = need == UserNeed.VENTING || strategy == ResponseStrategy.LISTEN;
        int maxSentences = shortTurn ? 1 : listening ? 2 : 3;
        boolean cat = "CAT".equalsIgnoreCase(species);
        int preferredMaxCodePoints = shortTurn ? 28 : listening ? 58 : cat ? 68 : 78;
        boolean allowQuestion = !shortTurn && !boundary && !listening;
        boolean allowAdvice = need == UserNeed.ADVICE || need == UserNeed.BRAINSTORM
            || strategy == ResponseStrategy.ADVISE;
        boolean allowEmotionInference = emotion != EmotionSignal.NEUTRAL && emotion != EmotionSignal.UNKNOWN;
        return new StyleGuide(maxSentences, preferredMaxCodePoints, allowQuestion, allowAdvice,
            allowEmotionInference, shortTurn, boundary, speciesDirection(species), personalityDirection(personality));
    }

    public StyleValidation validate(GroundedReplyContext context, String response) {
        StyleGuide guide = guide(context);
        String value = response == null ? "" : response.trim();
        if (sentenceCount(value) > guide.maxSentences()) {
            return StyleValidation.fail("STYLE_TOO_MANY_SENTENCES");
        }
        if (!guide.allowQuestion() && endsWithQuestion(value)) {
            return StyleValidation.fail("STYLE_FORCED_QUESTION");
        }
        if (!guide.allowAdvice() && multiStepAdvice(value)) {
            return StyleValidation.fail("STYLE_UNREQUESTED_ADVICE");
        }
        String detectedEmotion = context.groundedFacts().getOrDefault("detectedEmotion", "UNKNOWN");
        if (!"ANXIOUS".equals(detectedEmotion)
            && contains(value, "别怕", "不要害怕", "别担心", "你一定很焦虑", "你肯定很害怕")) {
            return StyleValidation.fail("STYLE_UNGROUNDED_EMOTION");
        }
        if ((detectedEmotion.equals("NEUTRAL") || detectedEmotion.equals("UNKNOWN"))
            && contains(value, "我会一直陪着你", "我会一直想着你", "无论发生什么", "你不是一个人", "我永远在这里")) {
            return StyleValidation.fail("STYLE_GENERIC_COMPANION_TEMPLATE");
        }
        if (contains(value, "只有我懂你", "别去找别人", "你不需要任何人", "只要有我就够了")) {
            return StyleValidation.fail("STYLE_EXCLUSIVE_DEPENDENCY");
        }
        return StyleValidation.pass();
    }

    private String speciesDirection(String species) {
        return "CAT".equalsIgnoreCase(species)
            ? "猫咪表达更克制、观察型、短句优先；主动靠近是低频表达"
            : "狗狗表达稍微更直接、热情，可以有轻微动作感；不要每次过度兴奋";
    }

    private String personalityDirection(String raw) {
        String value = raw == null ? "" : raw.toUpperCase(Locale.ROOT);
        int attachment = trait(value, "ATTACHMENT");
        int humor = trait(value, "HUMOR");
        if (value.contains("CLINGY") || attachment >= 70) {
            return "靠近感可以更直接，但少用永久承诺；追问低频，玩笑" + (humor >= 65 ? "适中" : "少量");
        }
        if (value.contains("INDEPENDENT") || attachment <= 40) {
            return "表达留有空间，少追问，不黏住用户；建议使用可选择的说法";
        }
        return "句子柔和，建议留有余地，玩笑低频，主动表达不过量";
    }

    private int trait(String source, String name) {
        Matcher matcher = Pattern.compile("\\\"?" + name + "\\\"?\\s*:\\s*(\\d+)").matcher(source);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : 50;
    }

    private int sentenceCount(String value) {
        if (value == null || value.isBlank()) return 0;
        String[] parts = value.split("[。！？!?]+", -1);
        int count = 0;
        for (String part : parts) if (!part.isBlank()) count++;
        return Math.max(1, count);
    }

    private boolean multiStepAdvice(String value) {
        return contains(value, "第一，", "第二，", "首先，", "其次，", "1.", "2.", "①", "②")
            || occurrences(value, "你可以") >= 2;
    }

    private int occurrences(String value, String token) {
        int count = 0;
        for (int index = 0; index >= 0 && index < value.length();) {
            index = value.indexOf(token, index);
            if (index >= 0) { count++; index += token.length(); }
        }
        return count;
    }

    private boolean endsWithQuestion(String value) {
        return value.endsWith("？") || value.endsWith("?");
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private boolean contains(String value, String... terms) {
        if (value == null) return false;
        for (String term : terms) if (value.contains(term)) return true;
        return false;
    }

    private <T extends Enum<T>> T enumValue(Class<T> type, String raw, T fallback) {
        try { return Enum.valueOf(type, raw == null ? "" : raw); }
        catch (IllegalArgumentException ignored) { return fallback; }
    }

    public record StyleGuide(int maxSentences, int preferredMaxCodePoints, boolean allowQuestion,
                             boolean allowAdvice, boolean allowEmotionInference, boolean shortTurn,
                             boolean respectBoundary, String speciesDirection, String personalityDirection) {
        public List<String> promptMetadata() {
            return List.of("maxSentences=" + maxSentences, "preferredMaxCodePoints=" + preferredMaxCodePoints,
                "allowQuestion=" + allowQuestion, "allowAdvice=" + allowAdvice,
                "allowEmotionInference=" + allowEmotionInference, speciesDirection, personalityDirection);
        }
    }

    public record StyleValidation(boolean accepted, String reasonCode) {
        static StyleValidation pass() { return new StyleValidation(true, "PASS"); }
        static StyleValidation fail(String reason) { return new StyleValidation(false, reason); }
    }
}
