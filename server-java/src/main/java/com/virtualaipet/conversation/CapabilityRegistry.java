package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** The provider may suggest an action, but this Java registry owns availability. */
@Component
public class CapabilityRegistry {
    private final Map<ActionType, Capability> capabilities = new EnumMap<>(ActionType.class);

    public CapabilityRegistry() {
        action(ActionType.PET_RECALL, "召回普通外出的宠物", List.of("active NORMAL_OUTING"));
        action(ActionType.MEMORY_CREATE, "保存用户明确要求记住的事实", List.of("non-empty content"));
        action(ActionType.MEMORY_FORGET, "遗忘当前宠物的一条用户记忆", List.of("matching active memory"));
        action(ActionType.MEMORY_UPDATE, "修正当前宠物的一条用户记忆", List.of("matching active memory", "new value"));
        action(ActionType.CARE_FEED, "给在家的宠物喂食", List.of("care available"));
        action(ActionType.CARE_TOUCH, "触摸在家的宠物", List.of("care available"));
        action(ActionType.CARE_PLAY, "陪在家的宠物玩", List.of("care available"));
        action(ActionType.EVENT_SUGGEST, "为当前待处理剧情提供建议", List.of("pending event advice"));
        action(ActionType.NORMAL_OUTING_START, "开始 60 秒普通外出", List.of("pet at home"));
        action(ActionType.PET_RENAME, "修改当前宠物名称", List.of("name 1-16 characters"));
        information(ActionType.GET_CURRENT_LOCATION, "读取宠物实时位置");
        information(ActionType.GET_CURRENT_STATE, "读取宠物实时状态");
        information(ActionType.GET_EVENT_STATUS, "读取当前事件状态");
        unsupported(ActionType.REMINDER_CREATE, "当前没有系统闹钟或定时提醒能力");
        unsupported(ActionType.PHONE_CALL, "当前不能拨打电话");
        unsupported(ActionType.CAMERA_VIEW, "当前没有摄像头或视觉输入");
        unsupported(ActionType.DEVICE_CONTROL, "当前不能控制手机或智能家居");
        unsupported(ActionType.PURCHASE, "当前不能购买真实物品");
        unsupported(ActionType.INTERNET_SEARCH, "当前聊天不具备联网搜索能力");
    }

    public CapabilityDecision decide(ActionRequest request, RealitySnapshot reality) {
        Capability capability = capabilities.get(request.actionType());
        if (capability == null) {
            return new CapabilityDecision(new Capability("NONE", "普通对话", CapabilityType.SUPPORTED_INFORMATION,
                List.of(), false, "PetReplyOrchestrator", "GroundedReplyContext"), true, ActionStatus.SUCCESS, "NO_ACTION");
        }
        if (capability.type() == CapabilityType.UNSUPPORTED_CAPABILITY) {
            return new CapabilityDecision(capability, false, ActionStatus.UNSUPPORTED, "CAPABILITY_NOT_SUPPORTED");
        }
        if (capability.type() == CapabilityType.SUPPORTED_INFORMATION) {
            return new CapabilityDecision(capability, true, ActionStatus.SUCCESS, "INFORMATION_AVAILABLE");
        }
        if (request.actionType() == ActionType.PET_RENAME && blank(request.parameters().get("name"))) {
            return missing(capability, "PET_NAME_REQUIRED");
        }
        if (request.actionType() == ActionType.MEMORY_CREATE && blank(request.parameters().get("content"))) {
            return missing(capability, "MEMORY_CONTENT_REQUIRED");
        }
        if (request.actionType() == ActionType.MEMORY_FORGET && blank(request.parameters().get("query"))) {
            return missing(capability, "MEMORY_TARGET_REQUIRED");
        }
        if (request.actionType() == ActionType.MEMORY_UPDATE && blank(request.parameters().get("newValue"))) {
            return missing(capability, "MEMORY_CORRECTION_REQUIRED");
        }
        String outing = reality.outingType() == null ? "NONE" : reality.outingType();
        if (request.actionType() == ActionType.PET_RECALL) {
            if ("STORY".equals(outing)) return blocked(capability, "STORY_OUTING_LOCKED");
            if (!"NORMAL".equals(outing)) return new CapabilityDecision(capability, false, ActionStatus.CONFLICT, "PET_ALREADY_HOME");
        }
        if (request.actionType() == ActionType.NORMAL_OUTING_START && !atHome(reality)) {
            return blocked(capability, "PET_STATE_NOT_HOME");
        }
        if (List.of(ActionType.CARE_FEED, ActionType.CARE_TOUCH, ActionType.CARE_PLAY).contains(request.actionType())
            && !reality.careAvailable()) return blocked(capability, "CARE_NOT_AVAILABLE");
        if (request.actionType() == ActionType.EVENT_SUGGEST
            && (reality.eventPhase() == null || !reality.eventPhase().contains("WAITING"))) {
            return blocked(capability, "NO_PENDING_EVENT_ADVICE");
        }
        return new CapabilityDecision(capability, true, ActionStatus.SUCCESS, "PRECONDITIONS_SATISFIED");
    }

    public List<Capability> available(RealitySnapshot reality) {
        return capabilities.entrySet().stream()
            .filter(entry -> decide(new ActionRequest(entry.getKey(), Map.of(), 1, ""), reality).canExecute())
            .map(Map.Entry::getValue).toList();
    }

    public Capability capability(ActionType type) { return capabilities.get(type); }

    private void action(ActionType type, String description, List<String> preconditions) {
        capabilities.put(type, new Capability(type.name(), description, CapabilityType.SUPPORTED_ACTION, preconditions,
            true, "ReliableActionService#" + type.name(), "ActionResult"));
    }
    private void information(ActionType type, String description) {
        capabilities.put(type, new Capability(type.name(), description, CapabilityType.SUPPORTED_INFORMATION, List.of(),
            false, "HardFactReplyService", "GroundedFactResult"));
    }
    private void unsupported(ActionType type, String description) {
        capabilities.put(type, new Capability(type.name(), description, CapabilityType.UNSUPPORTED_CAPABILITY, List.of(),
            false, "NONE", "ActionResult"));
    }
    private CapabilityDecision missing(Capability capability, String reason) {
        return new CapabilityDecision(capability, false, ActionStatus.MISSING_INFORMATION, reason);
    }
    private CapabilityDecision blocked(Capability capability, String reason) {
        Capability value = new Capability(capability.name(), capability.description(), CapabilityType.STATE_BLOCKED,
            capability.requiredPreconditions(), capability.sideEffect(), capability.executorName(), capability.resultType());
        return new CapabilityDecision(value, false, ActionStatus.REJECTED, reason);
    }
    private boolean atHome(RealitySnapshot reality) {
        return "NONE".equals(reality.outingType()) && !reality.sleeping()
            && ("HOME_IDLE".equals(reality.eventPhase()) || "HOME_IDLE_AFTER_EVENT".equals(reality.eventPhase())
                || reality.eventPhase() == null || reality.eventPhase().isBlank());
    }
    private boolean blank(String value) { return value == null || value.isBlank(); }
}
