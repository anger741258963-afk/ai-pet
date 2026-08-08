package com.virtualaipet.analytics;

import java.util.Set;

/** Closed, versioned server-side fact event catalogue. Database names are intentionally stable. */
public enum AnalyticsEventType {
    ADOPTION_COMPLETED("adoption_completed", Set.of("adoption_id", "pet_id", "species")),
    CHAT_REQUEST_ACCEPTED("chat_request_accepted", Set.of("message_id", "pet_id", "source")),
    CHAT_INTENT_DETECTED("chat_intent_detected", Set.of("intent", "need", "emotion", "strategy")),
    CHAT_CAPABILITY_DECIDED("chat_capability_decided", Set.of("action_type", "capability_type", "decision", "reason_code")),
    CHAT_ACTION_EXECUTED("chat_action_executed", Set.of("action_type", "status", "reason_code")),
    CHAT_ACTION_REJECTED("chat_action_rejected", Set.of("action_type", "status", "reason_code")),
    MEMORY_RETRIEVED("memory_retrieved", Set.of("memory_type", "source_type", "rank")),
    RESPONSE_VERIFICATION_FAILED("response_verification_failed", Set.of("reason_code", "intent")),
    CLARIFICATION_REQUESTED("clarification_requested", Set.of("action_type", "reason_code")),
    UNSUPPORTED_CAPABILITY_REQUESTED("unsupported_capability_requested", Set.of("action_type", "reason_code")),
    CHAT_REPLY_SUCCEEDED("chat_reply_succeeded", Set.of("message_id", "pet_id", "reply_mode", "feature", "latency_ms")),
    CHAT_REPLY_FAILED("chat_reply_failed", Set.of("message_id", "pet_id", "error_type", "feature", "retry_count")),
    MEMORY_CREATED("memory_created", Set.of("memory_id", "memory_type", "displayable", "candidate", "source_type")),
    MEMORY_CONFIRMED("memory_confirmed", Set.of("memory_id", "memory_type")),
    MEMORY_FORGOTTEN("memory_forgotten", Set.of("memory_id", "memory_type")),
    PROACTIVE_MESSAGE_CREATED("proactive_message_created", Set.of("message_id", "message_type", "target_type", "event_record_id")),
    PUSH_NOTIFICATION_CREATED("push_notification_created", Set.of("notification_id", "notification_type")),
    PUSH_SEND_SUCCEEDED("push_send_succeeded", Set.of("notification_id", "platform")),
    PUSH_SEND_FAILED("push_send_failed", Set.of("notification_id", "error_type", "platform")),
    PUSH_NOTIFICATION_OPENED("push_notification_opened", Set.of("notification_id")),
    PUSH_NOTIFICATION_REPLIED("push_notification_replied", Set.of("notification_id")),
    SHARED_MEMORY_CREATED("shared_memory_created", Set.of("shared_memory_id", "event_record_id", "memory_type")),
    EVENT_ADVICE_SUBMITTED("event_advice_submitted", Set.of("event_record_id", "event_type", "advice_type")),
    EVENT_COMPLETED("event_completed", Set.of("event_record_id", "event_type", "result_type")),
    RELATIONSHIP_MOMENT_CREATED("relationship_moment_created", Set.of("species", "moment_type", "relationship_day", "source_type", "channel")),
    RELATIONSHIP_MOMENT_DELIVERED("relationship_moment_delivered", Set.of("species", "moment_type", "relationship_day", "source_type", "channel", "success")),
    RELATIONSHIP_MOMENT_OPENED("relationship_moment_opened", Set.of("species", "moment_type", "relationship_day", "source_type", "channel")),
    MEMORY_PAYOFF_DELIVERED("memory_payoff_delivered", Set.of("species", "moment_type", "relationship_day", "source_type", "channel", "success")),
    FIRST_WEEK_RECAP_CREATED("first_week_recap_created", Set.of("species", "relationship_day", "source_type", "channel", "success")),
    FIRST_WEEK_RECAP_OPENED("first_week_recap_opened", Set.of("species", "relationship_day", "source_type", "channel")),
    PROVIDER_CALL_SUCCEEDED("provider_call_succeeded", Set.of("provider", "model", "feature", "status", "latency_bucket", "retry_count", "pricing_known")),
    PROVIDER_CALL_FAILED("provider_call_failed", Set.of("provider", "model", "feature", "status", "error_type", "latency_bucket", "retry_count", "pricing_known"));

    private final String eventName;
    private final Set<String> allowedProperties;

    AnalyticsEventType(String eventName, Set<String> allowedProperties) {
        this.eventName = eventName;
        this.allowedProperties = allowedProperties;
    }

    public String eventName() { return eventName; }
    public int version() { return 1; }
    public Set<String> allowedProperties() { return allowedProperties; }
}
