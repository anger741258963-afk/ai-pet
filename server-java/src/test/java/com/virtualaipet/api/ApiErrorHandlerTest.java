package com.virtualaipet.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

class ApiErrorHandlerTest {
    private final ApiErrorHandler handler = new ApiErrorHandler();

    @Test
    void temporaryChatFailureIsExplicitlyRetryable() {
        var response = handler.handleApi(
            new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "CHAT_PROVIDER_UNAVAILABLE", "暂时不可用"),
            request());

        assertThat(response.getBody()).containsEntry("retryable", true);
    }

    @Test
    void validationFailureIsExplicitlyNonRetryable() {
        var response = handler.handleApi(
            new ApiException(HttpStatus.BAD_REQUEST, "CHAT_MESSAGE_TOO_LONG", "消息过长"),
            request());

        assertThat(response.getBody()).containsEntry("retryable", false);
    }

    @Test
    void requestStillInProgressCanReuseTheSameRequestIdLater() {
        var response = handler.handleApi(
            new ApiException(HttpStatus.CONFLICT, "CHAT_REQUEST_IN_PROGRESS", "正在处理"),
            request());

        assertThat(response.getBody()).containsEntry("retryable", true);
    }

    @Test
    void burstRateLimitIsRetryableButDailyQuotaIsNot() {
        var burst = handler.handleApi(
            new ApiException(HttpStatus.TOO_MANY_REQUESTS, "CHAT_RATE_LIMITED", "发送太快"),
            request());
        var daily = handler.handleApi(
            new ApiException(HttpStatus.TOO_MANY_REQUESTS, "CHAT_DAILY_LIMIT_REACHED", "今日额度已用完"),
            request());

        assertThat(burst.getBody()).containsEntry("retryable", true);
        assertThat(daily.getBody()).containsEntry("retryable", false);
    }

    private MockHttpServletRequest request() {
        var request = new MockHttpServletRequest("POST", "/api/pets/PET_001/replies");
        request.setRemoteAddr("127.0.0.1");
        return request;
    }
}
