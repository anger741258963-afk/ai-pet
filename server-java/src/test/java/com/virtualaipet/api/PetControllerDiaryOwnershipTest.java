package com.virtualaipet.api;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;

import com.virtualaipet.auth.CurrentUserContext;
import com.virtualaipet.auth.OwnedPetResolver;
import com.virtualaipet.diary.DailyDiaryService;
import com.virtualaipet.diary.DiaryFavoriteService;
import com.virtualaipet.safety.ChatAbuseGuard;
import com.virtualaipet.safety.SafetyFeedbackService;
import com.virtualaipet.service.PetService;
import com.virtualaipet.timeline.PetTimelineService;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class PetControllerDiaryOwnershipTest {
    private final DailyDiaryService diaries = mock(DailyDiaryService.class);
    private final OwnedPetResolver ownership = mock(OwnedPetResolver.class);
    private final PetController controller = new PetController(mock(PetService.class), diaries,
        mock(DiaryFavoriteService.class), ownership, mock(ChatAbuseGuard.class), mock(SafetyFeedbackService.class));

    @Test
    void anotherUserCannotReadAndThereforeCannotMarkSomeoneElsesDiaryRead() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "无权访问该宠物"))
            .when(ownership).require(9L, "PET_OWNER");

        assertThatThrownBy(() -> controller.diary(new CurrentUserContext(9L), "PET_OWNER", LocalDate.of(2026, 7, 16)))
            .isInstanceOf(ApiException.class)
            .extracting(error -> ((ApiException) error).status())
            .isEqualTo(HttpStatus.FORBIDDEN);

        verify(diaries, never()).getDiary(anyString(), any());
    }

    @Test
    void anotherUserCannotReadTimeline() {
        PetTimelineService timeline = mock(PetTimelineService.class);
        PetController withTimeline = new PetController(mock(PetService.class), diaries,
            mock(DiaryFavoriteService.class), ownership, mock(ChatAbuseGuard.class), mock(SafetyFeedbackService.class),
            null, null, null, null, timeline);
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "无权访问该宠物"))
            .when(ownership).require(9L, "PET_OWNER");

        assertThatThrownBy(() -> withTimeline.timeline(new CurrentUserContext(9L), "PET_OWNER", "ALL", false, 20, null))
            .isInstanceOf(ApiException.class)
            .extracting(error -> ((ApiException) error).status())
            .isEqualTo(HttpStatus.FORBIDDEN);

        verify(timeline, never()).list(anyString(), anyString(), org.mockito.ArgumentMatchers.anyBoolean(),
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.isNull());
    }

    @Test
    void anotherUserCannotRecallSomeoneElsesNormalOuting() {
        PetService service = mock(PetService.class);
        PetController controller = new PetController(service, diaries,
            mock(DiaryFavoriteService.class), ownership, mock(ChatAbuseGuard.class), mock(SafetyFeedbackService.class));
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "无权访问该宠物"))
            .when(ownership).require(9L, "PET_OWNER");

        assertThatThrownBy(() -> controller.recallNormalOuting(new CurrentUserContext(9L), "PET_OWNER"))
            .isInstanceOf(ApiException.class)
            .extracting(error -> ((ApiException) error).status())
            .isEqualTo(HttpStatus.FORBIDDEN);

        verify(service, never()).recallNormalOuting("PET_OWNER");
    }
}
