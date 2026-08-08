package com.virtualaipet.memory;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class UserEventFeedbackExtractorTest {
    private final UserEventFeedbackExtractor extractor = new UserEventFeedbackExtractor();
    private final LocalDate today = LocalDate.of(2026, 7, 12);

    @Test
    void feelingGoodIsNotConfirmationOfSuccess() {
        var feedback = extractor.extract("JOB_INTERVIEW", "面试结束了，感觉还不错", today);

        assertThat(feedback).isPresent();
        assertThat(feedback.get().outcome()).isEqualTo(UserEventOutcome.COMPLETED_POSITIVE);
    }

    @Test
    void offerIsConfirmedSuccess() {
        assertThat(extractor.extract("JOB_INTERVIEW", "我拿到 offer 了", today).get().outcome())
            .isEqualTo(UserEventOutcome.SUCCEEDED);
    }

    @Test
    void failureCancellationAndPendingStayDistinct() {
        assertThat(extractor.extract("JOB_INTERVIEW", "面试没过", today).get().outcome()).isEqualTo(UserEventOutcome.FAILED);
        assertThat(extractor.extract("JOB_INTERVIEW", "面试取消了", today).get().outcome()).isEqualTo(UserEventOutcome.CANCELLED);
        assertThat(extractor.extract("JOB_INTERVIEW", "结果还不知道", today).get().outcome()).isEqualTo(UserEventOutcome.PENDING_RESULT);
    }

    @Test
    void nextWednesdayPostponementHasARealDate() {
        var feedback = extractor.extract("JOB_INTERVIEW", "面试改到下周三", today).get();

        assertThat(feedback.outcome()).isEqualTo(UserEventOutcome.POSTPONED);
        assertThat(feedback.postponedDate()).isEqualTo(LocalDate.of(2026, 7, 15));
    }

    @Test
    void ordinaryChatIsNotAnEventOutcome() {
        assertThat(extractor.extract("JOB_INTERVIEW", "今天湖边的风真舒服", today)).isEmpty();
    }
}
