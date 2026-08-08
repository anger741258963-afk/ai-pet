package com.virtualaipet.api;

import com.virtualaipet.auth.BearerTokenService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Local-only test helper. It is absent unless both the local profile and explicit flag are enabled. */
@RestController
@RequestMapping("/api/dev/auth")
@Profile({"local", "dev", "test"})
@ConditionalOnProperty(prefix = "virtual-pet.dev-auth", name = "enabled", havingValue = "true")
public class DevAuthController {
    private final JdbcTemplate jdbc;
    private final BearerTokenService tokens;

    public DevAuthController(JdbcTemplate jdbc, BearerTokenService tokens) {
        this.jdbc = jdbc;
        this.tokens = tokens;
    }

    @PostMapping("/pets/{petNo}/owner-token")
    public OwnerTokenView ownerToken(@PathVariable String petNo) {
        Long userId = jdbc.query("SELECT user_id FROM pet WHERE pet_no=? AND status=1", (rs, n) -> rs.getLong(1), petNo)
            .stream().findFirst().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "测试宠物不存在"));
        return new OwnerTokenView(tokens.issue(userId));
    }

    public record OwnerTokenView(String accessToken) { }
}
