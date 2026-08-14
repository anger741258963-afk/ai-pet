package com.virtualaipet.story.engine;

import static com.virtualaipet.api.ApiModels.*;

import com.virtualaipet.memory.MemoryCandidate;
import com.virtualaipet.api.UiFactText;
import com.virtualaipet.memory.MemoryStatus;
import com.virtualaipet.memory.MemoryType;
import com.virtualaipet.memory.PetMemoryService;
import com.virtualaipet.outing.OutingAdviceType;
import com.virtualaipet.outing.OutingCompletionService;
import com.virtualaipet.outing.OutingDecision;
import com.virtualaipet.outing.PetOutingDecision;
import com.virtualaipet.outing.PetOutingDecisionService;
import com.virtualaipet.outing.WorldFactReplyService;
import com.virtualaipet.chat.EventQuestionSemanticKey;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class D01LegacyStoryAdapter implements LegacyStoryAdapter {
    private final JdbcTemplate jdbc;
    private final PetMemoryService memories;
    private final PetOutingDecisionService decisions;
    private final OutingCompletionService completion;
    private final WorldFactReplyService facts;
    private final int storyDurationSeconds;

    public D01LegacyStoryAdapter(JdbcTemplate jdbc, PetMemoryService memories, PetOutingDecisionService decisions,
                                 OutingCompletionService completion, WorldFactReplyService facts,
                                 @Value("${virtual-pet.outing.story-duration-seconds:120}") int storyDurationSeconds) {
        this.jdbc = jdbc; this.memories = memories; this.decisions = decisions; this.completion = completion; this.facts = facts;
        this.storyDurationSeconds = Math.max(60, Math.min(180, storyDurationSeconds));
    }

    @Override public String storyCode() { return GenericStoryEngine.D01; }

    @Override public void triggerOrAdvance(StoryExecutionContext context, LocalDateTime now) {
        completion.completeDueOuting(new OutingCompletionService.OutingPet(context.petId(), context.species()), now);
    }

    @Override public GenericStoryEngine.AdviceResult applyAdvice(StoryExecutionContext context, long sourceMessageId, String message, LocalDateTime now) {
        Row row = lock(context.petId());
        if (row == null || !"WAITING_USER_CHOICE".equals(row.status())) return null;
        OutingAdviceType advice = advice(message);
        if (advice == null) return null;
        memories.upsertMemoryCandidate(context.petId(), new MemoryCandidate(MemoryType.PET_ADVICE, "D01_LEGACY_ADVICE",
            Map.of("eventId", storyCode(), "adviceType", advice.name(), "sourceText", message,
                "text", UiFactText.adviceMemory(advice.name(), message)),
            1, MemoryStatus.ACTIVE, 80, "CURIOUS", now, row.deadline(), "PET_ADVICE:" + storyCode() + ":" + row.id(),
            sourceMessageId, row.id(), List.of(storyCode())));
        PetOutingDecision decision = decisions.decide(context.personalityJson(), context.energy(), context.mood(), advice);
        if (decision.decision() == OutingDecision.STAY_HOME) {
            jdbc.update("UPDATE pet_event_record SET status='SKIPPED',choice_time=?,user_choice=?,pet_decision=?,matched_branch=?,completed_at=? WHERE id=? AND status='WAITING_USER_CHOICE'",
                now, advice.name(), decision.decision().name(), decision.matchedBranch(), now, row.id());
            jdbc.update("UPDATE pet_state SET current_status='HOME_IDLE',current_location='LAKE_HOUSE',current_action='IDLE',state_expected_end_at=NULL WHERE pet_id=?", context.petId());
            return new GenericStoryEngine.AdviceResult(row.id(), storyCode(), advice.name(), decision.decision().name(), "好，我今天先留在小屋。", "HOME_IDLE", "IDLE");
        }
        jdbc.update("UPDATE pet_event_record SET status='EXECUTING',choice_time=?,user_choice=?,pet_decision=?,matched_branch=? WHERE id=? AND status='WAITING_USER_CHOICE'",
            now, advice.name(), decision.decision().name(), decision.matchedBranch(), row.id());
        jdbc.update("UPDATE pet_state SET current_status='OUTING',current_location='MIST_FOREST',current_action='WALK',state_started_at=?,state_expected_end_at=?,last_advance_time=? WHERE pet_id=?",
            now, now.plusSeconds(storyDurationSeconds), now, context.petId());
        return new GenericStoryEngine.AdviceResult(row.id(), storyCode(), advice.name(), decision.decision().name(), "好，我会小心，也会记得回家的方向。", "OUTING", "WALK");
    }

    @Override public boolean isPendingAdvice(long petId, String message) { return current(petId) != null && advice(message) != null; }
    @Override public PendingDecisionView pendingDecision(long petId, String species) {
        Row row = current(petId);
        return row == null ? null : new PendingDecisionView(row.id(), storyCode(), "OUTING_PROPOSAL", "我想去树林附近看看，你觉得呢？", row.deadline(),
            List.of(new QuickReplyView("EXPLORE_CAREFULLY", "可以去，但要小心"), new QuickReplyView("DO_NOT_GO_TOO_FAR", "别走太远"), new QuickReplyView("STAY_HOME", "今天先别去了")));
    }
    @Override public DisplayStateView displayState(long petId) {
        Row row = current(petId);
        if (row == null) return null;
        return "EXECUTING".equals(row.status()) ? new DisplayStateView("正在外出", "它正在薄雾树林附近散步。", "一会儿后回来")
            : new DisplayStateView("正在考虑要不要外出", "它在想要不要去薄雾树林附近看看。", "等你的建议");
    }
    @Override public Optional<GenericStoryEngine.FactReply> factReply(long petId, String message) {
        var completed = facts.reply(petId, message)
            .map(value -> new GenericStoryEngine.FactReply(value.eventRecordId(), value.content(), "D01_LEGACY_FACT"));
        if (completed.isPresent()) return completed;
        Row row = current(petId);
        if (row == null || !"WAITING_USER_CHOICE".equals(row.status())) return Optional.empty();
        return switch (EventQuestionSemanticKey.classify(message)) {
            case EventQuestionSemanticKey.SAFETY -> Optional.of(new GenericStoryEngine.FactReply(row.id(),
                "现在还不能确定那道蓝色微光是否安全。我只知道它在薄雾树林方向忽明忽暗，来源仍然未知。", "D01_LEGACY_FACT"));
            case EventQuestionSemanticKey.REASON -> Optional.of(new GenericStoryEngine.FactReply(row.id(),
                "我注意到薄雾树林方向有一点忽明忽暗的蓝光，想去附近看看它是什么。不过我还没有出发，也不知道蓝光真正来自哪里。", "D01_LEGACY_FACT"));
            case EventQuestionSemanticKey.DEPARTURE_TIME -> Optional.of(new GenericStoryEngine.FactReply(row.id(),
                "我还没有出发，什么时候出发也还没有确定。", "D01_LEGACY_FACT"));
            case null, default -> Optional.empty();
        };
    }

    private Row current(long petId) { return jdbc.query("SELECT id,status,choice_deadline_at FROM pet_event_record WHERE pet_id=? AND event_id=? AND status IN ('WAITING_USER_CHOICE','EXECUTING') AND JSON_EXTRACT(structured_result_json,'$.definitionVersion') IS NULL ORDER BY id DESC LIMIT 1", (rs,n)->new Row(rs.getLong(1),rs.getString(2),rs.getTimestamp(3)==null?null:rs.getTimestamp(3).toLocalDateTime()),petId,storyCode()).stream().findFirst().orElse(null); }
    private Row lock(long petId) { return jdbc.query("SELECT id,status,choice_deadline_at FROM pet_event_record WHERE pet_id=? AND event_id=? AND JSON_EXTRACT(structured_result_json,'$.definitionVersion') IS NULL ORDER BY id DESC LIMIT 1 FOR UPDATE", (rs,n)->new Row(rs.getLong(1),rs.getString(2),rs.getTimestamp(3)==null?null:rs.getTimestamp(3).toLocalDateTime()),petId,storyCode()).stream().findFirst().orElse(null); }
    private OutingAdviceType advice(String value) { String text=value==null?"":value; if(text.contains("不要去")||text.contains("别去")||text.contains("别过去")||text.contains("不要过去")||text.contains("今天先别"))return OutingAdviceType.STAY_HOME; if(text.contains("小心")||text.contains("别走太远")||text.contains("早点回来")||text.contains("可以去")||text.contains("去看看"))return OutingAdviceType.EXPLORE_CAREFULLY; if(text.contains("自己决定")||text.contains("随你"))return OutingAdviceType.FOLLOW_YOUR_JUDGMENT; return null; }
    private record Row(long id,String status,LocalDateTime deadline) { }
}
