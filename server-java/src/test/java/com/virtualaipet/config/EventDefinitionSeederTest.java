package com.virtualaipet.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiModels.EventDefinition;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class EventDefinitionSeederTest {
    @Test
    @SuppressWarnings("unchecked")
    void containsSevenCompleteDays() throws Exception {
        EventDefinitionSeeder seeder = new EventDefinitionSeeder(new JdbcTemplate(), new ObjectMapper());
        Method method = EventDefinitionSeeder.class.getDeclaredMethod("definitions");
        method.setAccessible(true);
        List<EventDefinition> definitions = (List<EventDefinition>) method.invoke(seeder);

        assertThat(definitions).hasSize(7);
        assertThat(definitions).extracting(EventDefinition::dayIndex).containsExactly(1, 2, 3, 4, 5, 6, 7);
        assertThat(definitions).allSatisfy(definition ->
            assertThat(definition.outcomes().keySet()).containsExactlyInAnyOrderElementsOf(
                definition.options().stream().map(option -> option.optionId()).toList()));
        EventDefinition xiaoling = definitions.stream()
            .filter(definition -> definition.eventId().equals("D02_INJURED_XIAOLING"))
            .findFirst().orElseThrow();
        assertThat(xiaoling.options()).extracting(option -> option.optionId())
            .containsExactly("TAKE_HOME", "HELP_ON_SITE", "KEEP_DISTANCE", "FOLLOW_YOUR_JUDGMENT");
    }

    @Test
    @SuppressWarnings("unchecked")
    void firstWeekStoryletsAreSmallDataDefinitionsNotMainStoryGates() throws Exception {
        EventDefinitionSeeder seeder = new EventDefinitionSeeder(new JdbcTemplate(), new ObjectMapper());
        Method method = EventDefinitionSeeder.class.getDeclaredMethod("firstWeekStorylets");
        method.setAccessible(true);
        List<EventDefinition> storylets = (List<EventDefinition>) method.invoke(seeder);

        assertThat(storylets).extracting(EventDefinition::eventId)
            .containsExactly("FW_LEAF_AT_DOOR", "FW_DRAGONFLY_BY_LAKE", "FW_FOREST_AFTER_RAIN");
        assertThat(storylets).allSatisfy(storylet -> {
            assertThat(storylet.dayIndex()).isZero();
            assertThat(storylet.options()).isEmpty();
            assertThat(storylet.outcomes()).isEmpty();
        });
    }
}
