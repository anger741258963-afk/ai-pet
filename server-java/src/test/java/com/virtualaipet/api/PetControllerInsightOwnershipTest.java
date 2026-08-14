package com.virtualaipet.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.virtualaipet.auth.CurrentUserContext;
import com.virtualaipet.auth.OwnedPetResolver;
import com.virtualaipet.care.PetCareService;
import com.virtualaipet.diary.DailyDiaryService;
import com.virtualaipet.diary.DiaryFavoriteService;
import com.virtualaipet.memory.SharedMemoryService;
import com.virtualaipet.profile.ProfileOverviewService;
import com.virtualaipet.relationship.PetPreferenceInsightService;
import com.virtualaipet.relationship.RelationshipCoreService;
import com.virtualaipet.safety.ChatAbuseGuard;
import com.virtualaipet.safety.SafetyFeedbackService;
import com.virtualaipet.service.PetService;
import com.virtualaipet.timeline.PetTimelineService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class PetControllerInsightOwnershipTest {
    private final OwnedPetResolver ownership = mock(OwnedPetResolver.class);
    private final PetPreferenceInsightService insights = mock(PetPreferenceInsightService.class);
    private final PetController controller = new PetController(mock(PetService.class), mock(DailyDiaryService.class),
        mock(DiaryFavoriteService.class), ownership, mock(ChatAbuseGuard.class), mock(SafetyFeedbackService.class),
        mock(SharedMemoryService.class), mock(ProfileOverviewService.class), mock(RelationshipCoreService.class),
        mock(PetCareService.class), mock(PetTimelineService.class), insights);

    @Test
    void seenIsOwnedAndReturnsTheStableTarget() {
        var expected = new PetPreferenceInsightService.InsightView(12L, "PET_PREFERENCE",
            "PET_SELF_PREFERENCE", 31L, "关于小灰的新发现", "它好像越来越喜欢和你一起玩了。", "PET_PREFERENCES", 12L,
            LocalDateTime.of(2026, 8, 9, 10, 0));
        when(insights.markSeen("PET_OWNER", 12L)).thenReturn(expected);

        var actual = controller.markInsightSeen(new CurrentUserContext(7L), "PET_OWNER", 12L);

        assertThat(actual.targetType()).isEqualTo("PET_PREFERENCES");
        assertThat(actual.insightType()).isEqualTo("PET_PREFERENCE");
        assertThat(actual.sourceId()).isEqualTo(31L);
        verify(ownership).require(7L, "PET_OWNER");
        verify(insights).markSeen("PET_OWNER", 12L);
    }

    @Test
    void anotherUserCannotMarkInsightSeen() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "无权访问该宠物"))
            .when(ownership).require(9L, "PET_OWNER");

        assertThatThrownBy(() -> controller.markInsightSeen(new CurrentUserContext(9L), "PET_OWNER", 12L))
            .isInstanceOf(ApiException.class)
            .extracting(error -> ((ApiException) error).status())
            .isEqualTo(HttpStatus.FORBIDDEN);
        verify(insights, never()).markSeen("PET_OWNER", 12L);
    }
}
