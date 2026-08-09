package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;

import org.springframework.stereotype.Component;

/** Separates short conversation state from durable user facts. */
@Component
public class MemoryWritePolicy {
    public MemoryPersistenceDecision plan(String raw, Understanding understanding,
                                          String source, Long targetId) {
        MemoryWriteDecision decision = decide(raw, understanding);
        String memoryType = switch (decision) {
            case SHORT_TERM -> "USER_CURRENT_STATE";
            case EXPLICIT_MEMORY -> "USER_EXPLICIT";
            case EXPLICIT_FORGET, EXPLICIT_UPDATE -> "TARGETED_MUTATION";
            case CANDIDATE_LONG_TERM -> "AUTO_EXTRACTED";
            default -> "NONE";
        };
        return new MemoryPersistenceDecision(decision, understanding.subject(),
            understanding.speechAct(), memoryType, sensitive(raw) ? "SENSITIVE" : "NORMAL",
            source == null || source.isBlank() ? "CHAT" : source,
            understanding.actionRequest().confidence(), "FINALIZE", targetId);
    }

    public MemoryWriteDecision decide(String raw, Understanding understanding) {
        String text = raw == null ? "" : raw.trim();
        return switch (understanding.actionRequest().actionType()) {
            case MEMORY_CREATE -> MemoryWriteDecision.EXPLICIT_MEMORY;
            case MEMORY_FORGET -> MemoryWriteDecision.EXPLICIT_FORGET;
            case MEMORY_UPDATE -> MemoryWriteDecision.EXPLICIT_UPDATE;
            default -> {
                if (contains(text, "今天有点困", "今天很累", "最近很累", "今天心情不好")) {
                    yield MemoryWriteDecision.SHORT_TERM;
                }
                if (contains(text, "我喜欢", "我不喜欢", "我讨厌", "我以后都不", "我是程序员", "我明天", "我后天", "下周",
                    "别一直给我建议", "不喜欢别人一直追问", "别总问原因")) {
                    yield MemoryWriteDecision.CANDIDATE_LONG_TERM;
                }
                if (contains(text, "我的目标是", "我想完成", "我希望这周做完", "我希望按时上线")) {
                    yield MemoryWriteDecision.CANDIDATE_LONG_TERM;
                }
                yield MemoryWriteDecision.IGNORE;
            }
        };
    }

    private boolean contains(String value, String... terms) {
        for (String term : terms) if (value.contains(term)) return true;
        return false;
    }

    private boolean sensitive(String raw) {
        String value = raw == null ? "" : raw.toLowerCase();
        return contains(value, "密码", "验证码", "银行卡", "身份证", "api key", "token", "sk-");
    }
}
