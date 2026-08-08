package com.virtualaipet.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiException;
import org.junit.jupiter.api.Test;

class BearerTokenServiceTest {
    private final BearerTokenService tokens = new BearerTokenService(new ObjectMapper(), "test-auth-secret-with-at-least-thirty-two-bytes", 3600);

    @Test
    void issuesAndVerifiesUserBoundToken() {
        String token = tokens.issue(42L);
        assertThat(tokens.verify("Bearer " + token).userId()).isEqualTo(42L);
    }

    @Test
    void rejectsMissingAndForgedTokens() {
        assertThatThrownBy(() -> tokens.verify(null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tokens.verify("Bearer forged.token")).isInstanceOf(ApiException.class);
    }
}
