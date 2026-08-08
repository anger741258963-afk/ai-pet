package com.virtualaipet.api;

import com.virtualaipet.time.AppClock;
import jakarta.validation.constraints.NotBlank;
import java.time.ZonedDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dev/clock")
@Profile({"local", "dev", "test"})
@ConditionalOnProperty(prefix = "virtual-pet.dev-clock", name = "enabled", havingValue = "true")
public class DevClockController {
    private final AppClock clock;

    public DevClockController(AppClock clock) {
        this.clock = clock;
    }

    @PostMapping
    public ClockOverrideView set(@RequestBody ClockOverrideRequest request) {
        ZonedDateTime dateTime = ZonedDateTime.parse(request.now());
        clock.setDevOverride(dateTime);
        return new ClockOverrideView(dateTime.toString());
    }

    @DeleteMapping
    public ClockOverrideView reset() {
        clock.resetDevOverride();
        return new ClockOverrideView(null);
    }

    public record ClockOverrideRequest(@NotBlank String now) {}
    public record ClockOverrideView(String now) {}
}
