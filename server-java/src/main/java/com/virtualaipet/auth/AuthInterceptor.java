package com.virtualaipet.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {
    public static final String ATTRIBUTE = "currentUser";
    private final BearerTokenService tokens;
    public AuthInterceptor(BearerTokenService tokens) { this.tokens = tokens; }
    @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // Browser CORS preflight requests intentionally contain no Bearer token.
        // Authentication is enforced on the actual request that follows.
        if (CorsUtils.isPreFlightRequest(request)) return true;
        request.setAttribute(ATTRIBUTE, tokens.verify(request.getHeader("Authorization")));
        return true;
    }
}
