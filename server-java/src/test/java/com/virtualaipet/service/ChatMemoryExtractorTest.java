package com.virtualaipet.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.virtualaipet.memory.MemoryStatus;
import com.virtualaipet.memory.MemoryType;
import com.virtualaipet.outing.OutingAdviceType;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class ChatMemoryExtractorTest {
    private final ChatMemoryExtractor extractor = new ChatMemoryExtractor();
    private final LocalDateTime fixedNow = LocalDateTime.of(2026, 7, 11, 10, 0);

    @Test
    void extractsTomorrowInterviewAsActiveUpcomingEvent() {
        var candidates = extractor.extract("我明天要面试，有点紧张", ZoneId.of("Asia/Shanghai"), fixedNow, 12L);

        assertThat(candidates).anySatisfy(candidate -> {
            assertThat(candidate.memoryType()).isEqualTo(MemoryType.USER_UPCOMING_EVENT);
            assertThat(candidate.status()).isEqualTo(MemoryStatus.ACTIVE);
            assertThat(candidate.subject()).isEqualTo("JOB_INTERVIEW");
            assertThat(candidate.dedupKey()).isEqualTo("USER_UPCOMING_EVENT:JOB_INTERVIEW:2026-07-12");
            assertThat(candidate.validFrom()).isEqualTo(LocalDateTime.of(2026, 7, 12, 0, 0));
            assertThat(candidate.structuredContent()).containsEntry("eventDate", "2026-07-12");
            assertThat(candidate.structuredContent()).containsEntry("eventStatus", "UPCOMING");
            assertThat(candidate.structuredContent()).containsEntry("emotion", "NERVOUS");
            assertThat(candidate.sourceMessageId()).isEqualTo(12L);
        });
        assertThat(candidates).anySatisfy(candidate -> {
            assertThat(candidate.memoryType()).isEqualTo(MemoryType.OPEN_TOPIC);
            assertThat(candidate.dedupKey()).isEqualTo("OPEN_TOPIC:JOB_INTERVIEW:2026-07-12");
            assertThat(candidate.structuredContent()).containsEntry("status", "PENDING");
            assertThat(candidate.structuredContent()).containsEntry("followUpWindowStart", "2026-07-12T18:00");
            assertThat(candidate.structuredContent()).containsEntry("followUpWindowEnd", "2026-07-14T21:00");
        });
    }

    @Test
    void parsesAfterTomorrowExam() {
        var candidates = extractor.extract("我后天要考试", ZoneId.of("Asia/Shanghai"), fixedNow, 1L);

        assertThat(candidates).anySatisfy(candidate -> {
            assertThat(candidate.memoryType()).isEqualTo(MemoryType.USER_UPCOMING_EVENT);
            assertThat(candidate.subject()).isEqualTo("EXAM");
            assertThat(candidate.structuredContent()).containsEntry("eventDate", "2026-07-13");
        });
    }

    @Test
    void extractsTodayInterviewForSameDayDiaryFacts() {
        var candidates = extractor.extract("我今天要面试，有点紧张", ZoneId.of("Asia/Shanghai"), fixedNow, 3L);

        assertThat(candidates).anySatisfy(candidate -> {
            assertThat(candidate.memoryType()).isEqualTo(MemoryType.USER_UPCOMING_EVENT);
            assertThat(candidate.structuredContent()).containsEntry("eventDate", "2026-07-11");
        });
    }

    @Test
    void uncertainExpressionBecomesCandidate() {
        var candidates = extractor.extract("我可能下个月换工作", ZoneId.of("Asia/Shanghai"), fixedNow, 1L);

        assertThat(candidates).anySatisfy(candidate -> {
            assertThat(candidate.status()).isEqualTo(MemoryStatus.CANDIDATE);
            assertThat(candidate.memoryType()).isEqualTo(MemoryType.USER_FACT);
        });
    }

    @Test
    void currentStateGetsValidUntil() {
        var candidates = extractor.extract("我最近很累", ZoneId.of("Asia/Shanghai"), fixedNow, 1L);

        assertThat(candidates).anySatisfy(candidate -> {
            assertThat(candidate.memoryType()).isEqualTo(MemoryType.USER_CURRENT_STATE);
            assertThat(candidate.validUntil()).isEqualTo(fixedNow.plusDays(14));
        });
    }

    @Test
    void noDateDoesNotCreateActiveUpcomingEvent() {
        var candidates = extractor.extract("我有个面试", ZoneId.of("Asia/Shanghai"), fixedNow, 1L);

        assertThat(candidates).noneMatch(candidate ->
            candidate.memoryType() == MemoryType.USER_UPCOMING_EVENT
                && candidate.status() == MemoryStatus.ACTIVE);
    }

    @Test
    void extractsOutingAdviceForCurrentEvent() {
        var candidate = extractor.extractOutingAdvice("可以去，但别走太远", fixedNow, 7L,
            123L, "D01_FOREST_BLUE_LIGHT", fixedNow.plusMinutes(30));

        assertThat(candidate).isPresent();
        assertThat(candidate.get().memoryType()).isEqualTo(MemoryType.PET_ADVICE);
        assertThat(candidate.get().subject()).isEqualTo("FOREST_OUTING_ADVICE");
        assertThat(candidate.get().dedupKey()).isEqualTo("PET_ADVICE:D01_FOREST_BLUE_LIGHT:123");
        assertThat(candidate.get().relatedEventRecordId()).isEqualTo(123L);
        assertThat(candidate.get().structuredContent()).containsEntry("adviceType", OutingAdviceType.EXPLORE_CAREFULLY.name());
    }

    @Test
    void extractsStayHomeAndFollowJudgmentAdvice() {
        var stayHome = extractor.extractOutingAdvice("今天先别去了", fixedNow, 7L,
            123L, "D01_FOREST_BLUE_LIGHT", fixedNow.plusMinutes(30));
        var follow = extractor.extractOutingAdvice("随你决定", fixedNow, 8L,
            123L, "D01_FOREST_BLUE_LIGHT", fixedNow.plusMinutes(30));

        assertThat(stayHome).isPresent();
        assertThat(stayHome.get().structuredContent()).containsEntry("adviceType", OutingAdviceType.STAY_HOME.name());
        assertThat(follow).isPresent();
        assertThat(follow.get().structuredContent()).containsEntry("adviceType", OutingAdviceType.FOLLOW_YOUR_JUDGMENT.name());
    }

    @Test
    void normalExtractionDoesNotCreatePetAdviceWithoutPendingEvent() {
        var candidates = extractor.extract("小心一点", ZoneId.of("Asia/Shanghai"), fixedNow, 1L);

        assertThat(candidates).noneMatch(candidate -> candidate.memoryType() == MemoryType.PET_ADVICE);
    }

    @Test
    void extractsStructuredPreferenceAndRoutineWithoutSensitiveValues() {
        var preference = extractor.extract("我不喜欢下雨", ZoneId.of("Asia/Shanghai"), fixedNow, 1L);
        var routine = extractor.extract("我每周五都很忙", ZoneId.of("Asia/Shanghai"), fixedNow, 2L);
        var sensitive = extractor.extract("我的密码是 abc123", ZoneId.of("Asia/Shanghai"), fixedNow, 3L);

        assertThat(preference).anySatisfy(candidate -> {
            assertThat(candidate.memoryType()).isEqualTo(MemoryType.USER_PREFERENCE);
            assertThat(candidate.subject()).isEqualTo("WEATHER_RAIN");
            assertThat(candidate.structuredContent()).containsEntry("value", "DISLIKE");
        });
        assertThat(routine).anySatisfy(candidate -> {
            assertThat(candidate.memoryType()).isEqualTo(MemoryType.USER_FACT);
            assertThat(candidate.structuredContent()).containsEntry("factSubtype", "ROUTINE");
        });
        assertThat(sensitive).isEmpty();
    }

    @Test
    void plainWeekdayUsesUserLocalCalendarAndGoalHasExplicitSource() {
        var weekday = extractor.extract("我周六面试", ZoneId.of("Asia/Shanghai"), fixedNow, 21L);
        var goal = extractor.extract("我的目标是按时完成项目", ZoneId.of("Asia/Shanghai"), fixedNow, 22L);

        assertThat(weekday).anySatisfy(candidate -> {
            assertThat(candidate.memoryType()).isEqualTo(MemoryType.USER_UPCOMING_EVENT);
            assertThat(candidate.structuredContent()).containsEntry("eventDate", "2026-07-11");
        });
        assertThat(goal).anySatisfy(candidate -> {
            assertThat(candidate.subject()).isEqualTo("USER_GOAL");
            assertThat(candidate.structuredContent()).containsEntry("factSubtype", "GOAL");
            assertThat(candidate.sourceMessageId()).isEqualTo(22L);
        });
    }

    @Test
    void stableInteractionBoundaryIsAConfirmedPreferenceCandidate() {
        var candidates = extractor.extract("我不喜欢别人一直追问原因", ZoneId.of("Asia/Shanghai"), fixedNow, 23L);

        assertThat(candidates).anySatisfy(candidate -> {
            assertThat(candidate.memoryType()).isEqualTo(MemoryType.USER_PREFERENCE);
            assertThat(candidate.subject()).isEqualTo("INTERACTION_BOUNDARY");
            assertThat(candidate.structuredContent()).containsEntry("factSubtype", "INTERACTION_BOUNDARY");
            assertThat(candidate.status()).isEqualTo(MemoryStatus.ACTIVE);
        });
    }
}
