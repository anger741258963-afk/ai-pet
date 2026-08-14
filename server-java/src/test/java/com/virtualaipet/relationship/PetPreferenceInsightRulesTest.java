package com.virtualaipet.relationship;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class PetPreferenceInsightRulesTest {
    @Test void oneInteractionCannotFormStablePreference() {
        assertThat(PetPreferenceInsightService.stableLikeEligible(1, 1)).isFalse();
    }

    @Test void threePositiveInteractionsAcrossTwoPeriodsFormLike() {
        assertThat(PetPreferenceInsightService.stableLikeEligible(3, 2)).isTrue();
    }

    @Test void threeInteractionsInsideOnePeriodRemainCandidate() {
        assertThat(PetPreferenceInsightService.stableLikeEligible(3, 1)).isFalse();
    }

    @Test void twoPeriodsWithoutThreeEvidenceRemainCandidate() {
        assertThat(PetPreferenceInsightService.stableLikeEligible(2, 2)).isFalse();
    }

    @Test void saturatedCareIsNeverPositiveEvidence() {
        assertThat(PetPreferenceInsightService.eligibleCareEvidence(true, "NEED_MATCHED", "SATURATED", "PLAYFUL")).isFalse();
    }

    @Test void tiredRefusalIsNeverPositiveOrNegativePreferenceEvidence() {
        assertThat(PetPreferenceInsightService.eligibleCareEvidence(false, "ACTION_NOT_ALLOWED", "FRESH", "TIRED")).isFalse();
    }

    @Test void notAllowedCareIsNotPreferenceEvidence() {
        assertThat(PetPreferenceInsightService.eligibleCareEvidence(false, "ACTION_NOT_ALLOWED", "FRESH", "NEUTRAL")).isFalse();
    }

    @Test void acceptedPlayNeedMatchIsEvidence() {
        assertThat(PetPreferenceInsightService.eligibleCareEvidence(true, "NEED_MATCHED", "FRESH", "PLAYFUL")).isTrue();
    }

    @Test void acceptedCompanyNeedMatchIsEvidence() {
        assertThat(PetPreferenceInsightService.eligibleCareEvidence(true, "NEED_MATCHED", "FAMILIAR", "RELAXED")).isTrue();
    }

    @Test void onlyPlayAndCompanyUseTheNewPreferenceTable() {
        assertThat(PetPreferenceInsightService.supportsSelfPreference("PLAY")).isTrue();
        assertThat(PetPreferenceInsightService.supportsSelfPreference("KEEP_COMPANY")).isTrue();
        assertThat(PetPreferenceInsightService.supportsSelfPreference("TOUCH_CHEEK")).isFalse();
        assertThat(PetPreferenceInsightService.supportsSelfPreference("FEED")).isFalse();
    }

    @Test void ordinaryRelationshipScoreChangeDoesNotChangeStage() {
        assertThat(PetPreferenceInsightService.relationshipStage(2, 2, 2)).isEqualTo("NEW_COMPANION");
        assertThat(PetPreferenceInsightService.stageChanged("NEW_COMPANION", "NEW_COMPANION")).isFalse();
    }

    @Test void crossingFamiliarThresholdChangesStage() {
        assertThat(PetPreferenceInsightService.relationshipStage(8, 8, 8)).isEqualTo("FAMILIAR_COMPANION");
        assertThat(PetPreferenceInsightService.stageChanged("NEW_COMPANION", "FAMILIAR_COMPANION")).isTrue();
    }

    @Test void crossingTrustedThresholdChangesStage() {
        assertThat(PetPreferenceInsightService.relationshipStage(24, 24, 24)).isEqualTo("TRUSTED_COMPANION");
        assertThat(PetPreferenceInsightService.stageChanged("FAMILIAR_COMPANION", "TRUSTED_COMPANION")).isTrue();
    }

    @Test void sevenAndThirtyDayMilestonesUseOnlyRealCompanionDays() {
        assertThat(PetPreferenceInsightService.togetherEligible(6, 7)).isFalse();
        assertThat(PetPreferenceInsightService.togetherEligible(7, 7)).isTrue();
        assertThat(PetPreferenceInsightService.togetherEligible(29, 30)).isFalse();
        assertThat(PetPreferenceInsightService.togetherEligible(30, 30)).isTrue();
    }

    @Test void unsupportedTogetherMilestonesAreNotProduced() {
        assertThat(PetPreferenceInsightService.togetherEligible(365, 365)).isFalse();
    }

    @Test void structuredMilestonesNeverCollapseIntoEventSemantics() {
        assertThat(PetPreferenceInsightService.insightType("FIRST_STABLE_PREFERENCE"))
            .isEqualTo("PET_PREFERENCE");
        assertThat(PetPreferenceInsightService.insightType("FIRST_STABLE_INTERACTION_HABIT"))
            .isEqualTo("INTERACTION_HABIT");
        assertThat(PetPreferenceInsightService.insightType("RELATIONSHIP_STAGE_CHANGED"))
            .isEqualTo("RELATIONSHIP_CHANGE");
        assertThat(PetPreferenceInsightService.insightType("STORY_EVENT"))
            .isEqualTo("STORY_EVENT");
    }

    @Test void interactionHabitCopyNeverInventsARealPreference() {
        assertThat(RelationshipCoreService.interactionHabitNoticeText("HEAD", "PREFERRED"))
            .contains("习惯").doesNotContain("喜欢");
    }

    @Test void preferenceServiceHasNoProviderDependency() {
        assertThat(Arrays.stream(PetPreferenceInsightService.class.getDeclaredFields())
            .map(field -> field.getType().getName()))
            .noneMatch(name -> name.contains("Provider") || name.contains("PetContent") || name.contains("OpenAi"));
    }
}
