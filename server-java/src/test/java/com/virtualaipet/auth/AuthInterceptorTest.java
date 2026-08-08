package com.virtualaipet.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class AuthInterceptorTest {
    @Test
    void corsPreflightDoesNotRequireBearerToken() {
        BearerTokenService tokens = mock(BearerTokenService.class);
        AuthInterceptor interceptor = new AuthInterceptor(tokens);
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/pets");
        request.addHeader("Origin", "http://127.0.0.1:7357");
        request.addHeader("Access-Control-Request-Method", "POST");

        boolean allowed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertThat(allowed).isTrue();
        assertThat(request.getAttribute(AuthInterceptor.ATTRIBUTE)).isNull();
        verifyNoInteractions(tokens);
    }
}
