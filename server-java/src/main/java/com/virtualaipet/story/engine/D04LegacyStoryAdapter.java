package com.virtualaipet.story.engine;

import static com.virtualaipet.api.ApiModels.*;

import com.virtualaipet.story.BlueThreadInvestigationStoryService;
import com.virtualaipet.story.XiaolingStoryService;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class D04LegacyStoryAdapter implements LegacyStoryAdapter {
    private final BlueThreadInvestigationStoryService legacy;
    public D04LegacyStoryAdapter(BlueThreadInvestigationStoryService legacy){this.legacy=legacy;}
    @Override public String storyCode(){return GenericStoryEngine.D04;}
    @Override public void triggerOrAdvance(StoryExecutionContext c,LocalDateTime now){legacy.triggerOrAdvance(pet(c),now);}
    @Override public GenericStoryEngine.AdviceResult applyAdvice(StoryExecutionContext c,long source,String message,LocalDateTime now){var value=legacy.advise(pet(c),source,message,now);return value==null?null:new GenericStoryEngine.AdviceResult(value.eventRecordId(),storyCode(),message,"LEGACY_D04",value.reply(),"OUTING","WALK");}
    @Override public boolean isPendingAdvice(long petId,String message){return legacy.isPendingAdvice(petId,message);}
    @Override public PendingDecisionView pendingDecision(long petId,String species){return legacy.pending(petId);}
    @Override public DisplayStateView displayState(long petId){return legacy.displayState(petId);}
    @Override public Optional<GenericStoryEngine.FactReply> factReply(long petId,String message){return legacy.factReply(petId,message).map(value->new GenericStoryEngine.FactReply(value.eventRecordId()==null?0:value.eventRecordId(),value.content(),"D04_LEGACY_FACT"));}
    private XiaolingStoryService.PetContext pet(StoryExecutionContext c){return new XiaolingStoryService.PetContext(c.petId(),c.petNo(),c.species(),c.chapterCycle(),c.personalityJson(),c.energy(),c.mood());}
}
