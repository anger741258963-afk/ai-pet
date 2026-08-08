package com.virtualaipet.outing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class OutingCompletionServiceTest {
    private final OutingCompletionService service = new OutingCompletionService(null, new ObjectMapper(), null);

    @Test
    void carefulObserveProducesOnlyForestEdgeFactsWithoutAnItem() {
        var result = service.structuredResultFor("CAREFUL_OBSERVE");

        assertThat(result.location()).isEqualTo("MIST_FOREST_EDGE");
        assertThat(result.itemsGranted()).isEmpty();
        assertThat(result.facts()).extracting(fact -> fact.get("factCode"))
            .containsExactly("VISITED_FOREST_EDGE", "FOUND_SMALL_FOOTPRINTS", "SAW_FAINT_BLUE_LIGHT", "RETURNED_SAFELY")
            .doesNotContain("FOX", "FOUND_BLUE_FEATHER");
    }

    @Test
    void deepExploreProducesOneBlueFeatherAndNoNpcFacts() {
        var result = service.structuredResultFor("DEEP_EXPLORE");

        assertThat(result.location()).isEqualTo("MIST_FOREST_INNER_PATH");
        assertThat(result.itemsGranted()).containsExactly(new OutingCompletionService.GrantedItem("BLUE_FEATHER", 1));
        assertThat(result.asMap()).containsEntry("npcInteractions", java.util.List.of());
        assertThat(result.facts()).extracting(fact -> fact.get("factCode"))
            .containsExactly("VISITED_FOREST_INNER_PATH", "FOUND_BLUE_FEATHER", "HEARD_WING_SOUND", "RETURNED_TIRED");
    }

    @Test
    void nonOutingDecisionCannotBeCompletedAsAnOuting() {
        assertThatThrownBy(() -> service.structuredResultFor("STAY_HOME"))
            .hasMessageContaining("实际外出的决定");
    }
}
