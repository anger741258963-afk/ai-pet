package com.virtualaipet.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class UiFactTextTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void exposesOnlyNaturalCopyForKnownPersistedFacts() throws Exception {
        var result = json.readTree("""
            {"facts":["DISCOVERED_XIAOLING","XIAOLING_WING_INJURED"],
             "npcStatus":"RECOVERING_AT_HOME","relationshipDelta":30}
            """);

        assertThat(UiFactText.confirmedFacts(result)).containsExactly(
            "认识了叫小翎的小鸟", "确认小翎的一边翅膀看起来受伤");
        assertThat(UiFactText.npcStatus(result.path("npcStatus").asText()))
            .isEqualTo("正在湖边小屋休息恢复");
        assertThat(UiFactText.fact("UNCONFIRMED_UNKNOWN_CODE")).isNull();
    }

    @Test
    void legacyApiConstructorsRemainCompatible() {
        var event = new ApiModels.EventView(1L, "D01_FOREST_BLUE_LIGHT", 1, "标题", "描述",
            "PENDING", List.of(), null, null, null);
        var diary = new ApiModels.DiaryDetailView(null, "标题", "正文", "WARM", "SUCCESS", null);

        assertThat(event.context()).isNull();
        assertThat(diary.events()).isEmpty();
        assertThat(diary.userMoments()).isEmpty();
    }

    @Test
    void completedEventReadStateIsIndependentFromItsBusinessStatus() {
        var unread = new ApiModels.EventView(1L, "D01_FOREST_BLUE_LIGHT", 1, "标题", "描述",
            "COMPLETED", List.of(), null, null, "结果", null, false, null);
        var read = new ApiModels.EventView(1L, "D01_FOREST_BLUE_LIGHT", 1, "标题", "描述",
            "COMPLETED", List.of(), null, null, "结果", null, false, java.time.LocalDateTime.now());

        assertThat(unread.status()).isEqualTo("COMPLETED");
        assertThat(unread.resultReadAt()).isNull();
        assertThat(read.status()).isEqualTo("COMPLETED");
        assertThat(read.resultReadAt()).isNotNull();
    }

    @Test
    void mapsPersistedLocationCodesToUserFacingNames() {
        assertThat(UiFactText.location("MIST_FOREST_EDGE")).isEqualTo("薄雾树林边缘");
        assertThat(UiFactText.location("UNMAPPED_INTERNAL_CODE")).isNull();
    }

    @Test
    void turnsMemoryCodesAndDatabaseLikeSummariesIntoNaturalChinese() {
        assertThat(UiFactText.memoryText("PET_ADVICE", "D01", Map.of("adviceType", "ENCOURAGE")))
            .isEqualTo("你曾鼓励我继续试试看。");
        assertThat(UiFactText.memoryText("USER_FACT", "OCCUPATION", Map.of("value", "程序员")))
            .isEqualTo("你是一名程序员。");
        assertThat(UiFactText.memoryText("USER_FACT", "OCCUPATION", Map.of("displayText", "我改成了新的称呼")))
            .isEqualTo("我改成了新的称呼");
        assertThat(UiFactText.visibleText("你建议我：RETURN_TO_FOREST", "fallback"))
            .isEqualTo("你曾建议我陪小翎回到树林。");
        assertThat(UiFactText.visibleText("FOUND_FIBER_CLUSTER", "fallback"))
            .doesNotContain("FOUND_FIBER_CLUSTER");
        assertThat(UiFactText.visibleText("PET_ADVICE: FOLLOW_TRACE_CAREFULLY", "fallback"))
            .doesNotContain("PET_ADVICE", "FOLLOW_TRACE_CAREFULLY");
    }

    @Test
    void relationshipMemoryFormatterRejectsInternalRowsAndUsesNaturalAdoptionCopy() {
        assertThat(UiFactText.memoryTextOrNull("SHARED_IMPORTANT_EVENT", "ADOPTION",
            Map.of("petName", "三百", "text", "主人为我取了名字：三百")))
            .contains("你为我取了名字“三百”。");
        assertThat(UiFactText.memoryTextOrNull("UNRESOLVED_CLUE", "FAINT_BLUE_LIGHT", Map.of()))
            .isEmpty();
        assertThat(UiFactText.memoryTextOrNull("PET_EXPERIENCE", "D01_FOREST_BLUE_LIGHT", Map.of()))
            .isEmpty();
        assertThat(UiFactText.memoryTextOrNull("PET_ADVICE", "D01", Map.of("adviceType", "ENCOURAGE")))
            .contains("你曾鼓励我继续试试看。");
        assertThat(UiFactText.memoryTextOrNull("PET_ADVICE", "D01", Map.of("adviceType", "TAKE_HOME")))
            .contains("你决定把我带回家。");
        assertThat(UiFactText.memoryTextOrNull("USER_PREFERENCE", "GENERAL",
            Map.of("preference", "GENERAL", "sourceText", "你是不是不喜欢我")))
            .contains("你曾问过我是不是不喜欢你。");
    }
}
