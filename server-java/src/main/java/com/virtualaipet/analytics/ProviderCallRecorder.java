package com.virtualaipet.analytics;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;

/** Persists one row per actual remote Provider attempt; prompts and model output are never accepted here. */
@Service
public final class ProviderCallRecorder {
    private static final Logger log = LoggerFactory.getLogger(ProviderCallRecorder.class);
    private final JdbcTemplate jdbc;
    private final ProviderPricingCatalog pricing;
    private final AnalyticsEventService analytics;

    public ProviderCallRecorder(JdbcTemplate jdbc, ProviderPricingCatalog pricing, AnalyticsEventService analytics) {
        this.jdbc = jdbc; this.pricing = pricing; this.analytics = analytics;
    }

    public Call start(ProviderCallRequest request) {
        LocalDateTime started = LocalDateTime.now(ZoneOffset.UTC);
        try {
            KeyHolder keys = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                var statement = connection.prepareStatement("""
                    INSERT INTO provider_call_log(request_id,user_id,feature,provider,model,configured_max_tokens,status,retry_count,started_at)
                    VALUES (?,?,?,?,?,?,'IN_FLIGHT',?,?)
                    """, new String[] {"id"});
                statement.setString(1, require(request.requestId(), "requestId"));
                if (request.userId() == null) statement.setNull(2, java.sql.Types.BIGINT); else statement.setLong(2, request.userId());
                statement.setString(3, require(request.feature(), "feature")); statement.setString(4, require(request.provider(), "provider"));
                statement.setString(5, require(request.model(), "model")); statement.setInt(6, Math.max(1, request.configuredMaxTokens()));
                statement.setInt(7, Math.max(0, request.retryCount())); statement.setTimestamp(8, Timestamp.valueOf(started)); return statement;
            }, keys);
            if (keys.getKey() == null) throw new IllegalStateException("provider call id missing");
            return new Call(keys.getKey().longValue(), request, started);
        } catch (RuntimeException failure) {
            log.error("provider_call_start_record_failed feature={} error={}", request == null ? "UNKNOWN" : request.feature(), failure.getClass().getSimpleName());
            return new Call(null, request, started);
        }
    }

    public void success(Call call, Usage usage, String providerRequestId) { success(call, usage, providerRequestId, "stop"); }
    public void success(Call call, Usage usage, String providerRequestId, String finishReason) { finish(call, "SUCCESS", usage, providerRequestId, null, null, finishReason); }
    public void failure(Call call, Usage usage, String errorType, Integer httpStatus) { failure(call, usage, errorType, httpStatus, null); }
    public void failure(Call call, Usage usage, String errorType, Integer httpStatus, String finishReason) { finish(call, "FAILED", usage, null, errorType, httpStatus, finishReason); }

    private void finish(Call call, String status, Usage usage, String providerRequestId, String errorType, Integer httpStatus, String finishReason) {
        if (call == null) return;
        LocalDateTime finished = LocalDateTime.now(ZoneOffset.UTC);
        long latency = Math.max(0, java.time.Duration.between(call.startedAt(), finished).toMillis());
        ProviderCostCalculator.Usage safeUsage = usage == null ? new ProviderCostCalculator.Usage(0, 0, 0, 0) : usage.asCostUsage();
        ProviderCostCalculator.Price price = pricing.find(call.request().provider(), call.request().model());
        Long cost = ProviderCostCalculator.costMicros(safeUsage, price);
        if (call.id() != null) try {
            jdbc.update("""
                UPDATE provider_call_log SET provider_request_id=?,input_tokens=?,output_tokens=?,cached_input_tokens=?,reasoning_tokens=?,
                    latency_ms=?,status=?,error_type=?,finish_reason=?,http_status=?,cost_micros=?,currency=?,pricing_version=?,finished_at=? WHERE id=?
                """, providerRequestId, safeUsage.inputTokens(), safeUsage.outputTokens(), safeUsage.cachedInputTokens(), safeUsage.reasoningTokens(),
                latency, status, errorType, finishReason, httpStatus, cost, price == null ? "USD" : price.currency(),
                price == null ? null : price.pricingVersion(), finished, call.id());
        } catch (RuntimeException failure) {
            log.error("provider_call_finish_record_failed id={} status={} error={}", call.id(), status, failure.getClass().getSimpleName());
        }
        AnalyticsEventType type = "SUCCESS".equals(status) ? AnalyticsEventType.PROVIDER_CALL_SUCCEEDED : AnalyticsEventType.PROVIDER_CALL_FAILED;
        String eventKey = call.id() == null ? call.request().requestId() + ":" + call.request().retryCount() : String.valueOf(call.id());
        Map<String, Object> properties = "SUCCESS".equals(status)
            ? Map.of("provider", call.request().provider(), "model", call.request().model(), "feature", call.request().feature(), "status", status,
                "latency_bucket", bucket(latency), "retry_count", call.request().retryCount(), "pricing_known", price != null)
            : Map.of("provider", call.request().provider(), "model", call.request().model(), "feature", call.request().feature(), "status", status,
                "error_type", errorType == null ? "UNKNOWN" : errorType, "latency_bucket", bucket(latency),
                "retry_count", call.request().retryCount(), "pricing_known", price != null);
        analytics.recordSafely(new AnalyticsEventService.AnalyticsEventCommand(type,
            AnalyticsEventService.deterministicId(type, eventKey), call.request().userId(), null, call.request().requestId(),
            null, null, null, properties));
    }

    private String require(String value, String name) { if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required"); return value; }
    private String bucket(long latency) { return latency < 500 ? "LT_500MS" : latency < 2000 ? "LT_2S" : latency < 10000 ? "LT_10S" : "GE_10S"; }
    public record ProviderCallRequest(String requestId, Long userId, String feature, String provider, String model, int retryCount,
                                      int configuredMaxTokens) {
        public ProviderCallRequest(String requestId, Long userId, String feature, String provider, String model, int retryCount) {
            this(requestId, userId, feature, provider, model, retryCount, 1);
        }
    }
    public record Call(Long id, ProviderCallRequest request, LocalDateTime startedAt) { }
    public record Usage(long inputTokens, long outputTokens, long cachedInputTokens, long reasoningTokens) {
        ProviderCostCalculator.Usage asCostUsage() { return new ProviderCostCalculator.Usage(inputTokens, outputTokens, cachedInputTokens, reasoningTokens); }
    }
}
