package com.virtualaipet.safety;

import com.virtualaipet.api.ApiException;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ChatAbuseGuard {
    private final Clock clock = Clock.systemUTC();
    private final Map<String, ArrayDeque<Long>> minute = new HashMap<>();
    private final Map<String, ArrayDeque<Long>> hour = new HashMap<>();
    private final Map<String, ArrayDeque<Long>> repeats = new HashMap<>();
    private final Set<Long> activeUsers = new HashSet<>();
    private final Set<String> seenRequestIds = new LinkedHashSet<>();
    private final int perMinute;
    private final int perHour;
    private final int repeatedLimit;

    public ChatAbuseGuard(@Value("${virtual-pet.chat.rate-limit.per-minute:10}") int perMinute,
                          @Value("${virtual-pet.chat.rate-limit.per-hour:60}") int perHour,
                          @Value("${virtual-pet.chat.rate-limit.repeated-content:3}") int repeatedLimit) {
        this.perMinute = Math.max(1, perMinute); this.perHour = Math.max(this.perMinute, perHour);
        this.repeatedLimit = Math.max(1, repeatedLimit);
    }

    public synchronized Lease acquire(long userId, String ip, String requestId, String content) {
        if (!activeUsers.add(userId)) throw new ApiException(HttpStatus.CONFLICT, "CHAT_REQUEST_IN_PROGRESS", "上一条消息还在处理中，请稍等");
        String requestKey = requestId == null || requestId.isBlank() ? null : userId + ":" + requestId.trim();
        try {
            if (requestKey != null && seenRequestIds.contains(requestKey)) return new Lease(this, userId, requestKey);
            long now = clock.millis();
            enforce(minute, "u:" + userId, now, 60_000, perMinute);
            enforce(hour, "u:" + userId, now, 3_600_000, perHour);
            if (ip != null && !ip.isBlank()) enforce(minute, "ip:" + ip, now, 60_000, perMinute * 3);
            String normalized = SafetyTextNormalizer.normalize(content).toLowerCase(java.util.Locale.ROOT);
            String repeatKey = userId + ":" + Integer.toHexString(normalized.hashCode());
            enforce(repeats, repeatKey, now, 60_000, repeatedLimit);
            return new Lease(this, userId, requestKey);
        } catch (RuntimeException exception) {
            activeUsers.remove(userId); throw exception;
        }
    }

    private void enforce(Map<String, ArrayDeque<Long>> buckets, String key, long now, long window, int limit) {
        ArrayDeque<Long> values = buckets.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        while (!values.isEmpty() && values.peekFirst() <= now - window) values.removeFirst();
        if (values.size() >= limit) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "CHAT_RATE_LIMITED", "消息发送得太快了，请稍后再试");
        values.addLast(now);
    }

    private synchronized void release(long userId, String requestKey) {
        activeUsers.remove(userId);
        if (requestKey != null) {
            seenRequestIds.add(requestKey);
            while (seenRequestIds.size() > 10_000) seenRequestIds.remove(seenRequestIds.iterator().next());
        }
    }
    public static final class Lease implements AutoCloseable {
        private ChatAbuseGuard owner; private final long userId; private final String requestKey;
        private Lease(ChatAbuseGuard owner, long userId, String requestKey) { this.owner = owner; this.userId = userId; this.requestKey = requestKey; }
        @Override public void close() { if (owner != null) { owner.release(userId, requestKey); owner = null; } }
    }
}
