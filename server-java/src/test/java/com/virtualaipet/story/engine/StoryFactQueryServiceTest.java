package com.virtualaipet.story.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StoryFactQueryServiceTest {
    @Test
    void genericDayWordDoesNotHijackAUserLifeEvent() {
        assertFalse(StoryFactQueryService.d01Question("我今天要面试，有点紧张"));
        assertFalse(StoryFactQueryService.d01Question("面试结束了，感觉还不错"));
        assertFalse(StoryFactQueryService.d01Question("你能看见我吗"));
    }

    @Test
    void actualD01QuestionsStillMatch() {
        assertTrue(StoryFactQueryService.d01Question("你今天去了哪里？"));
        assertTrue(StoryFactQueryService.d01Question("你在树林看到蓝光了吗？"));
        assertTrue(StoryFactQueryService.d01Question("为什么想去树林附近？"));
        assertTrue(StoryFactQueryService.d01Question("那道蓝色微光安全吗？"));
    }
}
