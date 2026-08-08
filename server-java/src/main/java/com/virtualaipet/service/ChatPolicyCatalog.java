package com.virtualaipet.service;

import com.virtualaipet.chat.ChatPlanPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ChatPolicyCatalog {
    private final ChatPlanPolicy free;
    private final ChatPlanPolicy vipMonthly;
    private final ChatPlanPolicy vipYearly;

    public ChatPolicyCatalog(
        @Value("${virtual-pet.chat.plans.free.max-message-code-points:100}") int freeMaxMessage,
        @Value("${virtual-pet.chat.plans.free.daily-limit:30}") int freeDailyLimit,
        @Value("${virtual-pet.chat.plans.free.max-history-messages:20}") int freeHistory,
        @Value("${virtual-pet.chat.max-output-code-points:1000}") int maxOutput,
        @Value("${virtual-pet.chat.plans.vip-monthly.max-message-code-points:300}") int monthlyMaxMessage,
        @Value("${virtual-pet.chat.plans.vip-monthly.daily-limit:100}") int monthlyDailyLimit,
        @Value("${virtual-pet.chat.plans.vip-yearly.max-message-code-points:500}") int yearlyMaxMessage,
        @Value("${virtual-pet.chat.plans.vip-yearly.daily-limit:200}") int yearlyDailyLimit
    ) {
        free = policy("FREE", freeMaxMessage, freeDailyLimit, freeHistory, maxOutput);
        vipMonthly = policy("VIP_MONTHLY", monthlyMaxMessage, monthlyDailyLimit, freeHistory, maxOutput);
        vipYearly = policy("VIP_YEARLY", yearlyMaxMessage, yearlyDailyLimit, freeHistory, maxOutput);
    }

    public ChatPlanPolicy policy(String planCode) {
        return switch (planCode == null ? "FREE" : planCode.trim().toUpperCase()) {
            case "VIP_MONTHLY" -> vipMonthly;
            case "VIP_YEARLY" -> vipYearly;
            default -> free;
        };
    }

    private ChatPlanPolicy policy(String code, int maxMessage, int dailyLimit, int history, int output) {
        return new ChatPlanPolicy(code, Math.max(1, maxMessage), Math.max(1, dailyLimit),
            Math.max(1, history), Math.max(1, output));
    }
}
