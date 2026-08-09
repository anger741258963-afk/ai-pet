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
import com.virtualaipet.diary.DailyDiaryService;
import com.virtualaipet.diary.DiaryFavoriteService;
import com.virtualaipet.safety.ChatAbuseGuard;
import com.virtualaipet.safety.SafetyFeedbackService;
import com.virtualaipet.service.PetService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class PetControllerEventReadOwnershipTest {
    private final PetService service = mock(PetService.class);
    private final OwnedPetResolver ownership = mock(OwnedPetResolver.class);
    private final PetController controller = new PetController(service, mock(DailyDiaryService.class),
        mock(DiaryFavoriteService.class), ownership, mock(ChatAbuseGuard.class), mock(SafetyFeedbackService.class));

    @Test
    void completedResultReadRequiresPetOwnershipAndReturnsThePersistedReadFact() {
        var expected = new ApiModels.EventView(11L, "D01_FOREST_BLUE_LIGHT", 1, "门外的蓝色微光", "描述",
            "COMPLETED", List.of(), null, null, "结果", null, false, LocalDateTime.of(2026, 8, 9, 10, 0));
        when(service.markEventResultRead("PET_OWNER", 11L)).thenReturn(expected);

        var actual = controller.markEventResultRead(new CurrentUserContext(7L), "PET_OWNER", 11L);

        assertThat(actual.resultReadAt()).isEqualTo(expected.resultReadAt());
        verify(ownership).require(7L, "PET_OWNER");
        verify(service).markEventResultRead("PET_OWNER", 11L);
    }

    @Test
    void anotherUserCannotMarkAnEventResultRead() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "无权访问该宠物"))
            .when(ownership).require(9L, "PET_OWNER");

        assertThatThrownBy(() -> controller.markEventResultRead(new CurrentUserContext(9L), "PET_OWNER", 11L))
            .isInstanceOf(ApiException.class)
            .extracting(error -> ((ApiException) error).status())
            .isEqualTo(HttpStatus.FORBIDDEN);

        verify(service, never()).markEventResultRead("PET_OWNER", 11L);
    }
}
