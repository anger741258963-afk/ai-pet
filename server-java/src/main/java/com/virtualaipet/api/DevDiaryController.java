package com.virtualaipet.api;

import com.virtualaipet.diary.DailyDiaryService;
import com.virtualaipet.auth.AuthInterceptor;
import com.virtualaipet.auth.CurrentUserContext;
import com.virtualaipet.auth.OwnedPetResolver;
import java.time.LocalDate;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Test-only diary trigger; production never creates this controller bean. */
@RestController
@RequestMapping("/api/dev/diaries")
@Profile({"local", "dev", "test"})
@ConditionalOnProperty(prefix = "virtual-pet.dev-clock", name = "enabled", havingValue = "true")
public class DevDiaryController {
    private final DailyDiaryService diaries;
    private final OwnedPetResolver ownership;

    public DevDiaryController(DailyDiaryService diaries, OwnedPetResolver ownership) {
        this.diaries = diaries;
        this.ownership = ownership;
    }

    @PostMapping("/{petNo}/generate")
    public ApiModels.DiaryDetailView generate(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                                              @PathVariable String petNo, @RequestParam LocalDate diaryDate) {
        ownership.require(user.userId(), petNo);
        DailyDiaryService.DiaryDetail value = diaries.forceGenerate(petNo, diaryDate);
        List<ApiModels.DiaryEventDetailView> events = value.events().stream().map(event ->
            new ApiModels.DiaryEventDetailView(event.title(), event.userAdvice(), event.petDecision(),
                event.resultText(), event.locationDisplayName(), event.npcName(), event.npcStatus(), event.npcLocation(),
                event.relationshipDelta(), event.newFacts(), event.locationCode(), event.locationDisplayName())).toList();
        List<ApiModels.DiaryUserMomentView> userMoments = value.userMoments().stream().map(moment ->
            new ApiModels.DiaryUserMomentView(moment.summary(), moment.outcome(), moment.emotion())).toList();
        return new ApiModels.DiaryDetailView(value.diaryDate(), value.title(), value.content(), value.emotion(),
            value.generationStatus(), value.createdAt(), events, userMoments, value.sharedMoments());
    }
}
