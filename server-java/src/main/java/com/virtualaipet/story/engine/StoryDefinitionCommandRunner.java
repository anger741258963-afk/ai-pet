package com.virtualaipet.story.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Small local operator command used by tools; it is not exposed through an HTTP endpoint. */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class StoryDefinitionCommandRunner implements ApplicationRunner {
    private final String command;
    private final String file;
    private final ObjectMapper json;
    private final StoryDefinitionPublisher publisher;
    private final StoryDefinitionRepository repository;
    private final ConfigurableApplicationContext context;

    public StoryDefinitionCommandRunner(@Value("${story.definition.command:}") String command,
                                        @Value("${story.definition.file:}") String file, ObjectMapper json,
                                        StoryDefinitionPublisher publisher, StoryDefinitionRepository repository,
                                        ConfigurableApplicationContext context) {
        this.command = command; this.file = file; this.json = json; this.publisher = publisher; this.repository = repository; this.context = context;
    }

    @Override public void run(ApplicationArguments args) throws Exception {
        if (command.isBlank()) return;
        if ("list".equals(command)) {
            repository.publishedDefinitions().forEach(value -> System.out.printf("%s v%d %s %s%n", value.storyCode(), value.version(), value.status(), value.checksum()));
            context.close();
            return;
        }
        if (file.isBlank()) throw new IllegalArgumentException("story.definition.file is required");
        var source = json.readTree(Files.readString(Path.of(file)));
        if ("validate".equals(command)) {
            publisher.validate(source);
            System.out.println("VALID definition " + source.path("storyCode").asText() + " v" + source.path("version").asInt());
            context.close();
            return;
        }
        if ("publish".equals(command)) {
            StoryDefinition published = publisher.publish(source);
            System.out.printf("PUBLISHED %s v%d %s%n", published.storyCode(), published.version(), published.checksum());
            context.close();
            return;
        }
        throw new IllegalArgumentException("Unknown story.definition.command: " + command);
    }
}
