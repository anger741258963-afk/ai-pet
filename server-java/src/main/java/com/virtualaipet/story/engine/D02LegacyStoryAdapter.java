package com.virtualaipet.story.engine;

import static com.virtualaipet.api.ApiModels.*;

import com.virtualaipet.story.XiaolingStoryService;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class D02LegacyStoryAdapter implements LegacyStoryAdapter {
    private final XiaolingStoryService legacy;
    public D02LegacyStoryAdapter(XiaolingStoryService legacy) { this.legacy = legacy; }
    @Override public String storyCode() { return GenericStoryEngine.D02; }
    @Override public void triggerOrAdvance(StoryExecutionContext context, LocalDateTime now) { legacy.triggerOrAdvance(pet(context), now); }
    @Override public GenericStoryEngine.AdviceResult applyAdvice(StoryExecutionContext context,long source,String message,LocalDateTime now){var value=legacy.applyAdvice(pet(context),source,message,now);return value==null?null:new GenericStoryEngine.AdviceResult(value.eventRecordId(),storyCode(),value.advice().name(),value.decision().name(),value.reply(),"OUTING","WALK");}
    @Override public boolean isPendingAdvice(long petId,String message){return legacy.isPendingAdvice(petId,message);}
    @Override public PendingDecisionView pendingDecision(long petId,String species){return legacy.pendingDecision(petId,species);}
    @Override public DisplayStateView displayState(long petId){return legacy.displayState(petId);}
    @Override public Optional<GenericStoryEngine.FactReply> factReply(long petId,String message){return legacy.factReply(petId,message).map(value->new GenericStoryEngine.FactReply(value.eventRecordId()==null?0:value.eventRecordId(),value.content(),"D02_LEGACY_FACT"));}
    private XiaolingStoryService.PetContext pet(StoryExecutionContext c){return new XiaolingStoryService.PetContext(c.petId(),c.petNo(),c.species(),c.chapterCycle(),c.personalityJson(),c.energy(),c.mood());}
}
