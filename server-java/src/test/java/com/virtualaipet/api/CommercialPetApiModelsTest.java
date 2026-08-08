package com.virtualaipet.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiModels.AdoptRequest;
import com.virtualaipet.api.ApiModels.ChoiceRequest;
import com.virtualaipet.api.ApiModels.EventOption;
import com.virtualaipet.api.ApiModels.DiaryFavoriteView;
import com.virtualaipet.api.ApiModels.DiarySummaryView;
import com.virtualaipet.api.ApiModels.RenamePetRequest;
import com.virtualaipet.api.ApiModels.PetReplyView;
import com.virtualaipet.api.ApiModels.PetReplyRequest;
import com.virtualaipet.api.ApiModels.ChatMessageView;
import com.virtualaipet.api.ApiModels.CareActionView;
import com.virtualaipet.api.ApiModels.TouchRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

class CommercialPetApiModelsTest {
    @Test
    void adoptionRequestUsesExplicitPetType() {
        AdoptRequest request = new AdoptRequest("USR_1", PetTypeEnum.CAT, "栗子");

        assertThat(request.personality()).isNull();
        assertThat(request.petType()).isEqualTo(PetTypeEnum.CAT);
    }

    @Test
    void petTypeIsTheOnlyAdoptionAndPetJsonField() throws Exception {
        var json = new ObjectMapper();
        var request = json.readValue("{\"userNo\":\"USR_1\",\"petType\":\"DOG\",\"name\":\"团子\"}", AdoptRequest.class);
        var pet = new ApiModels.PetView("PET_1", PetTypeEnum.CAT, "栗子", "NEWBORN", "CHAPTER_01", 1);

        assertThat(request.petType()).isEqualTo(PetTypeEnum.DOG);
        assertThat(json.writeValueAsString(pet)).contains("\"petType\":\"CAT\"").doesNotContain("species");
        assertThatThrownBy(() -> json.readValue("{\"userNo\":\"USR_1\",\"petType\":\"BIRD\",\"name\":\"团子\"}", AdoptRequest.class))
            .isInstanceOf(Exception.class);
    }

    @Test
    void commercialPersonalityAndRenameAreValidated() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();

            assertThat(validator.validate(new AdoptRequest("USR_1", PetTypeEnum.CAT, "栗子", "GENTLE"))).isEmpty();
            assertThat(validator.validate(new AdoptRequest("USR_1", PetTypeEnum.CAT, "栗子", "UNKNOWN"))).isNotEmpty();
            assertThat(validator.validate(new AdoptRequest("USR_1", null, "栗子", "GENTLE"))).isNotEmpty();
            assertThat(validator.validate(new RenamePetRequest("12345678901234567"))).isNotEmpty();
        }
    }

    @Test
    void eventAdviceKeepsLegacyBodyAndAddsIdempotencyMetadata() {
        var legacy = new ChoiceRequest("BE_CAREFUL");
        var current = new ChoiceRequest("BE_CAREFUL", "evt-request-1");
        var option = new EventOption("BE_CAREFUL", "可以去，但要小心");

        assertThat(legacy.requestId()).isNull();
        assertThat(current.requestId()).isEqualTo("evt-request-1");
        assertThat(option.enabled()).isTrue();
    }

    @Test
    void diaryFavoriteIsAnExplicitServerFact() {
        var summary = new DiarySummaryView(
            java.time.LocalDate.of(2026, 7, 17), "标题", "摘要", "SUCCESS",
            true, false, java.time.LocalDateTime.now(), false, true);
        var result = new DiaryFavoriteView(summary.diaryDate(), summary.favorite());

        assertThat(summary.favorite()).isTrue();
        assertThat(result.favorite()).isTrue();
    }

    @Test
    void chatTimesUseIsoOffsetValuesAtTheApiBoundary() {
        var userAt = java.time.OffsetDateTime.parse("2026-07-18T18:53:01+08:00");
        var replyAt = java.time.OffsetDateTime.parse("2026-07-18T18:53:02+08:00");
        var reply = new PetReplyView("我还没决定。", "FALLBACK", "template", 29, false,
            "PREPARING_OUTING", "IDLE", userAt, replyAt);
        var history = new ChatMessageView(1L, "request-1", "USER", "什么时候出发？",
            "NORMAL", userAt);

        assertThat(reply.userCreatedAt()).isEqualTo(userAt);
        assertThat(reply.replyCreatedAt()).isEqualTo(replyAt);
        assertThat(history.createdAt().getOffset()).isEqualTo(java.time.ZoneOffset.ofHours(8));
    }

    @Test
    void touchRequestOnlyAcceptsRealRiveBackedRegionsAndGestures() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertThat(validator.validate(new TouchRequest("TOUCH_1", "HEAD", "STROKE", 700))).isEmpty();
            assertThat(validator.validate(new TouchRequest("TOUCH_1", "PAW", "STROKE", 700))).isNotEmpty();
            assertThat(validator.validate(new TouchRequest("TOUCH_1", "HEAD", "SHAKE", 700))).isNotEmpty();
        }
    }

    @Test
    void careActionCarriesSemanticReactionInsteadOfAnAssetName() {
        var view = new CareActionView(
            "TOUCH_HEAD", "NEED_MATCHED", "ENJOYED", "FRESH",
            "它舒服地眯起了眼睛。", "WANTS_COMPANY", "NONE", "CALM",
            true, java.time.LocalDateTime.parse("2026-07-23T12:05:00"));

        assertThat(view.reactionCode()).isEqualTo("ENJOYED");
        assertThat(view.repeatStage()).isEqualTo("FRESH");
    }

    @Test
    void chatProfileConfirmationSourcesAreAccepted() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();

            assertThat(validator.validate(new PetReplyRequest("确认设置为弟弟", "request-1", "PROFILE_GENDER_CONFIRM"))).isEmpty();
            assertThat(validator.validate(new PetReplyRequest("不要设置性别", "request-2", "PROFILE_GENDER_CANCEL"))).isEmpty();
        }
    }
}
