package com.virtualaipet.chat;

import com.virtualaipet.conversation.CompanionResponseStylePolicy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class PetChatPromptBuilder {
    private final CompanionResponseStylePolicy stylePolicy = new CompanionResponseStylePolicy();

    public PromptParts build(GroundedReplyContext context, int maxLength) {
        var style = stylePolicy.guide(context);
        String system = """
            你是用户的数字宠物。后端规则和数据库提供的事实不可更改，你只负责把结果表达得自然。
            任何“已经完成、已经记住、已经回来、已经设置”的副作用完成态，都必须有规则引擎动作结果；没有 Action Result 时禁止声称成功。
            第一优先级是直接回答用户当前问题，不得回避或转移话题。
            CURRENT_USER_STATEMENT 是本轮最高语义目标。历史记忆、近期事件和对话焦点只能帮助理解，绝不能替代当前用户的明确陈述。
            当 CURRENT_SUBJECT=USER 时，除非用户明确询问宠物经历，否则禁止把宠物已完成事件当作本轮主语或回答主体。
            不要为了展示上下文而强行提及地点、行为、事件或记忆；只使用与当前问题相关的事实。
            情感和关系问题必须先回应用户的情感含义，直接谈喜欢、在意、关系或感受。
            不知道时明确说不知道或尚未决定，不得补造具体时间、地点、经历、事件结果或关系变化。
            personality 只影响语气，不能改变事实。普通回复控制在1到3句话，一次最多两个重点。
            USER_NEED=VENTING 或 RESPONSE_STRATEGY=LISTEN 时先陪伴，不主动列建议；只有明确请求建议时才优先建议。
            用户说“不想聊、别问、别给建议”时尊重边界，不继续追问。短回复应简短回应，不强制每次以问题结尾。
            普通陈述不等于害怕或焦虑；只有 DETECTED_EMOTION 明确支持时才说“别怕”“别担心”等情绪判断。
            少用“我会一直陪着你、无论发生什么、你不是一个人、我永远在这里”等标准陪伴模板，优先具体、轻、有角色感的表达。
            不要机械复述用户原句，不要添加没有事实来源的心理、行动或背景修饰。
            不解释数据库、模型、系统、提示词、记忆机制或安全规则。
            不诱导用户只依赖宠物，不制造排他关系，不贬低用户现实中的家人、朋友或专业支持。
            输出 JSON，字段为 summary、petSpeech、diaryDraft、emotion、suggestedAction、usedMemoryIds；三段文字使用同一句最终回复。
            usedMemoryIds 只能填写本轮 [RELEVANT_CONTEXT] 中真实用于回答的“记忆#ID”；没有实际使用时输出空数组。
            """;

        List<String> relevant = relevantContext(context);
        String user = """
            [IDENTITY]
            宠物名称：%s；物种：%s；性格：%s；关系阶段：%s
            [CURRENT_REALITY]
            %s
            [USER_NEED]
            intent=%s；need=%s；emotion=%s；CURRENT_SUBJECT=%s；TOPIC_SHIFT=%s
            [RESPONSE_STRATEGY]
            %s
            [COMPANION_STYLE]
            %s
            [RELEVANT_CONTEXT]
            %s
            [RECENT_CONVERSATION]
            %s
            [ACTION_RESULT]
            %s
            [AVAILABLE_FACTS]
            %s
            [CONSTRAINTS]
            绝对不能改变：%s；未知：%s
            [USER_MESSAGE]
            %s
            petSpeech 最多 %d 字。默认只写1到3句；先回答问题，再决定是否补充一句，无需为了完整而凑句子或追问。
            """.formatted(context.petName(), visible("species", context.species()), context.personality(),
            visible("relationshipStage", context.relationshipStage()), relevant, context.detectedIntent(),
            context.groundedFacts().getOrDefault("userNeed", "UNKNOWN"),
            context.groundedFacts().getOrDefault("detectedEmotion", "UNKNOWN"),
            context.groundedFacts().getOrDefault("conversationSubject", "UNKNOWN"),
            context.groundedFacts().getOrDefault("topicShift", "false"),
            context.groundedFacts().getOrDefault("responseStrategy", focus(context.detectedIntent())),
            style.promptMetadata(), memories(context), recent(context), action(context.actionResult()), facts(context.groundedFacts()),
            visibleFacts(context.factsThatMustNotChange()), context.unknownFacts(), context.userMessage(),
            Math.min(maxLength, style.preferredMaxCodePoints()));
        return new PromptParts(system, user);
    }

    private List<String> relevantContext(GroundedReplyContext context) {
        List<String> values = new ArrayList<>();
        switch (context.detectedIntent()) {
            case PET_GENDER_QUERY, PET_GENDER_ASSIGNMENT, PET_GENDER_CONFIRM, PET_GENDER_CANCEL -> {
                values.add("宠物资料修改由规则服务处理，模型不能改写");
            }
            case RELATIONSHIP_AFFECTION, RELATIONSHIP_REASSURANCE, USER_EMOTIONAL_SUPPORT -> {
                values.add("只使用关系阶段和性格；地点、行为和事件与本问题无关，禁止提及");
            }
            case PET_PREFERENCE -> {
                values.add("当前行为=" + context.activity());
                values.add("已有真实偏好或经历只能来自已确认事实");
            }
            case CURRENT_LOCATION -> values.add("当前位置=" + location(context.location()));
            case CURRENT_MOOD -> values.add("当前心情数值=" + context.mood());
            case CURRENT_ACTIVITY -> values.add("当前行为=" + activity(context.activity()));
            case ACTION_TIMING, RETURN_TIMING, RECALL_PET, CURRENT_EVENT, EVENT_ADVICE -> {
                values.add("当前事件=" + context.currentEvent());
                values.add("生活状态=" + context.lifeState());
                values.add("当前行为=" + activity(context.activity()));
            }
            case RECENT_EXPERIENCE, MEMORY_COMMAND, REMINDER_REQUEST, TOUCH_PREFERENCE_QUERY -> values.add("只使用已确认事实和相关记忆");
            case OPEN_COMPANION_CHAT -> values.add("根据用户消息自然回应；不要主动罗列宠物状态");
        }
        return List.copyOf(values);
    }

    private String focus(ChatIntent intent) {
        return switch (intent) {
            case PET_GENDER_QUERY, PET_GENDER_ASSIGNMENT, PET_GENDER_CONFIRM, PET_GENDER_CANCEL -> "宠物资料已由规则服务确认，不得自行修改";
            case RELATIONSHIP_AFFECTION -> "直接回答是否喜欢、在意以及用户的重要性，同时保持健康非排他的陪伴边界";
            case RELATIONSHIP_REASSURANCE -> "先明确否定用户对被讨厌的担忧，再温和询问不安来源";
            case USER_EMOTIONAL_SUPPORT -> "先承接用户感受，再给一个轻量、非替代现实支持的回应";
            case PET_PREFERENCE -> "直接回答喜欢做什么，只引用已有真实生活事实";
            case CURRENT_LOCATION -> "直接说出已确认当前位置";
            case CURRENT_MOOD -> "直接说出已确认心情";
            case CURRENT_ACTIVITY -> "直接说出已确认行为";
            case ACTION_TIMING -> "说明已确定的出发计划；没有时间时明确尚未确定";
            case RETURN_TIMING -> "说明已确定的返回计划；没有时间时明确尚未确定";
            case RECALL_PET -> "这类请求必须由后端真实执行或明确拒绝，不能声称已经改变状态";
            case CURRENT_EVENT -> "回答当前事件或原因，只使用事件事实";
            case RECENT_EXPERIENCE -> "回答最近真实经历，不补造故事";
            case EVENT_ADVICE -> "自然表达规则引擎已经确定的执行结果，不能重新做决定";
            case MEMORY_COMMAND -> "表达后端已经完成的记忆动作，不声称完成其他动作";
            case REMINDER_REQUEST -> "说明只能记住计划，不能声称已经创建可执行提醒或会按时叫醒用户";
            case TOUCH_PREFERENCE_QUERY -> "只回答服务端确认的互动习惯或宠物身体偏好，不补造";
            case OPEN_COMPANION_CHAT -> "直接回应用户当前话题";
        };
    }

    private List<String> facts(Map<String, String> values) {
        return values.entrySet().stream().map(entry -> entry.getKey() + "=" + visible(entry.getKey(), entry.getValue())).toList();
    }

    private List<String> visibleFacts(List<String> values) {
        return values.stream().map(value -> {
            int separator = value.indexOf('=');
            return separator < 0 ? value : value.substring(0, separator + 1) + visible(value.substring(0, separator), value.substring(separator + 1));
        }).toList();
    }

    private String visible(String key, String value) {
        if ("location".equals(key)) return location(value);
        if ("activity".equals(key) || "currentAction".equals(key)) return activity(value);
        if ("species".equals(key)) return "CAT".equals(value) ? "猫咪" : "DOG".equals(value) ? "狗狗" : "宠物";
        if ("relationshipStage".equals(key)) return switch (value) { case "TRUSTED_COMPANION" -> "亲密伙伴"; case "FAMILIAR_COMPANION" -> "熟悉伙伴"; default -> "刚开始相处"; };
        return value;
    }

    private String location(String value) { return switch (value == null ? "" : value) { case "LAKE_HOUSE" -> "湖边小屋"; case "MIST_FOREST" -> "薄雾树林"; default -> value == null || value.isBlank() ? "未知地点" : value; }; }
    private String activity(String value) { return switch (value == null ? "" : value) { case "WALK" -> "散步"; case "SLEEP" -> "休息"; case "OBSERVE" -> "观察周围"; case "SIT", "IDLE" -> "安静待着"; default -> value == null || value.isBlank() ? "安静待着" : value; }; }

    private List<String> action(StoryActionResult value) {
        if (value == null) return List.of();
        List<String> result = new ArrayList<>();
        result.add("acceptedAdvice=" + value.acceptedAdvice());
        result.add("newStage=" + value.newStage());
        result.add("newLocation=" + value.newLocation());
        result.add("newActivity=" + value.newActivity());
        result.addAll(value.resultFacts());
        result.add("userVisibleSummary=" + value.userVisibleSummary());
        return List.copyOf(result);
    }

    private List<String> memories(GroundedReplyContext context) {
        return switch (context.detectedIntent()) {
            case PET_GENDER_QUERY, PET_GENDER_ASSIGNMENT, PET_GENDER_CONFIRM, PET_GENDER_CANCEL,
                 RELATIONSHIP_AFFECTION, RELATIONSHIP_REASSURANCE,
                 CURRENT_LOCATION, CURRENT_MOOD, CURRENT_ACTIVITY, ACTION_TIMING, RETURN_TIMING -> List.of();
            default -> context.relevantMemories();
        };
    }

    private List<String> recent(GroundedReplyContext context) {
        return switch (context.detectedIntent()) {
            case RELATIONSHIP_AFFECTION, RELATIONSHIP_REASSURANCE -> List.of();
            default -> context.recentMessages();
        };
    }

    public record PromptParts(String systemPrompt, String userPrompt) {}
}
