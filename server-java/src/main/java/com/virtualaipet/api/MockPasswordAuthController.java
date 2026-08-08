package com.virtualaipet.api;

import com.virtualaipet.auth.BearerTokenService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Local-only account/password facade for manual QA. It deliberately reuses the existing user table. */
@RestController
@RequestMapping("/api/dev/mock-auth")
@Profile({"local", "dev", "test"})
@ConditionalOnProperty(prefix = "virtual-pet.mock-password-auth", name = "enabled", havingValue = "true")
public class MockPasswordAuthController {
    private static final String TYPE = "MOCK_PASSWORD";
    private final JdbcTemplate jdbc;
    private final BearerTokenService tokens;

    public MockPasswordAuthController(JdbcTemplate jdbc, BearerTokenService tokens) {
        this.jdbc = jdbc;
        this.tokens = tokens;
    }

    @PostMapping("/register")
    public ApiModels.UserView register(@Valid @RequestBody MockPasswordRequest request) {
        String account = account(request.account());
        if (!jdbc.query("SELECT id FROM `user` WHERE test_code=?", (rs, n) -> rs.getLong(1), account).isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "这个测试账号已存在，请直接登录");
        }
        String userNo = "USR_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        String nickname = request.nickname() == null || request.nickname().isBlank() ? request.account() : request.nickname().trim();
        try {
            jdbc.update("INSERT INTO `user` (user_no,auth_type,device_id,test_code,nickname,last_login_at) VALUES (?,?,?,?,?,NOW(3))",
                userNo, TYPE, credentialKey(account, request.password()), account, nickname);
        } catch (DuplicateKeyException exception) {
            // The preflight lookup above is intentionally user friendly, but
            // the database constraint remains the source of truth for two
            // simultaneous registration requests.
            throw new ApiException(HttpStatus.CONFLICT, "这个测试账号已存在，请直接登录");
        }
        return user(account);
    }

    @PostMapping("/login")
    public ApiModels.UserView login(@Valid @RequestBody MockPasswordRequest request) {
        String account = account(request.account());
        String stored = jdbc.query("SELECT device_id FROM `user` WHERE test_code=? AND auth_type=? AND status=1",
            (rs, n) -> rs.getString(1), account, TYPE).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "账号或密码不正确"));
        if (!MessageDigest.isEqual(stored.getBytes(StandardCharsets.UTF_8), credentialKey(account, request.password()).getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "账号或密码不正确");
        }
        jdbc.update("UPDATE `user` SET last_login_at=NOW(3) WHERE test_code=?", account);
        return user(account);
    }

    private ApiModels.UserView user(String account) {
        return jdbc.query("SELECT id,user_no,nickname,locale,timezone FROM `user` WHERE test_code=?", (rs, n) ->
            new ApiModels.UserView(rs.getString("user_no"), rs.getString("nickname"), rs.getString("locale"),
                rs.getString("timezone"), false, tokens.issue(rs.getLong("id"))), account).getFirst();
    }

    private String account(String value) { return "MOCK:" + value.trim().toLowerCase(); }
    private String credentialKey(String account, String password) {
        try { return "PWD:" + java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(password.getBytes(StandardCharsets.UTF_8))) + ":" + account; }
        catch (Exception exception) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "测试密码无法处理"); }
    }

    public record MockPasswordRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_]{3,32}") String account,
        @NotBlank @Size(min = 4, max = 64) String password,
        @Size(max = 64) String nickname
    ) { }
}
