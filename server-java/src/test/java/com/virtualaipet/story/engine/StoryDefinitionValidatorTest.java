package com.virtualaipet.story.engine;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class StoryDefinitionValidatorTest {
    private final ObjectMapper json = new ObjectMapper();
    private final StoryDefinitionValidator validator = new StoryDefinitionValidator(
        new StoryCustomHandlerRegistry(List.of(() -> "KNOWN_HANDLER")));

    @Test void acceptsControlledDefinition() throws Exception { assertDoesNotThrow(() -> validator.validate(definition("{}"))); }
    @Test void rejectsDuplicatePhase() throws Exception { assertThrows(IllegalArgumentException.class, () -> validator.validate(definition("{\"phases\":[{\"code\":\"A\"},{\"code\":\"A\"},{\"code\":\"COMPLETED\"}]}"))); }
    @Test void rejectsMissingCompletedPath() throws Exception { assertThrows(IllegalArgumentException.class, () -> validator.validate(definition("{\"phases\":[{\"code\":\"A\"}]}"))); }
    @Test void rejectsUnknownOperator() throws Exception { assertThrows(IllegalArgumentException.class, () -> validator.validate(definition("{}", "{\"operator\":\"RUN_SQL\"}"))); }
    @Test void rejectsUnknownHandler() throws Exception { assertThrows(IllegalArgumentException.class, () -> validator.validate(new StoryDefinition(0,"TEST",1,"Test",StoryDefinitionStatus.DRAFT,"NOPE",json.readTree("{}"),json.readTree("{\"phases\":[{\"code\":\"A\"},{\"code\":\"COMPLETED\"}]}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),"x",null))); }
    @Test void rejectsUnknownTemplateField() throws Exception { assertThrows(IllegalArgumentException.class, () -> validator.validate(new StoryDefinition(0,"TEST",1,"Test",StoryDefinitionStatus.DRAFT,null,json.readTree("{}"),json.readTree("{\"phases\":[{\"code\":\"A\"},{\"code\":\"COMPLETED\"}]}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{\"template\":\"{{unknown}}\"}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),"x",null))); }
    @Test void rejectsIllegalEffect() throws Exception { assertThrows(IllegalArgumentException.class, () -> validator.validate(new StoryDefinition(0,"TEST",1,"Test",StoryDefinitionStatus.DRAFT,null,json.readTree("{}"),json.readTree("{\"phases\":[{\"code\":\"A\"},{\"code\":\"COMPLETED\"}]}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{\"effects\":[{\"effect\":\"EXECUTE_SQL\"}]}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),"x",null))); }

    private StoryDefinition definition(String phases) throws Exception { return definition(phases, "{}"); }
    private StoryDefinition definition(String phases, String trigger) throws Exception {
        String phase = "{}".equals(phases) ? "{\"phases\":[{\"code\":\"A\"},{\"code\":\"COMPLETED\"}]}" : phases;
        return new StoryDefinition(0,"TEST",1,"Test",StoryDefinitionStatus.DRAFT,"KNOWN_HANDLER",json.readTree(trigger),json.readTree(phase),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),"x",null);
    }
}
