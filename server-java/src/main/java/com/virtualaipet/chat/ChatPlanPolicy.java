package com.virtualaipet.chat;

public record ChatPlanPolicy(
    String planCode,
    int maxMessageCodePoints,
    int dailyLimit,
    int maxHistoryMessages,
    int maxOutputCodePoints
) {}
