package com.virtualaipet.chat;

import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class ChatIntentDetector {
    public ChatIntent detect(String raw) {
        String text = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (contains(text, "弟弟还是妹妹", "男生还是女生", "什么性别", "性别是什么")) {
            return ChatIntent.PET_GENDER_QUERY;
        }
        if (contains(text, "不要设置性别", "先不设置", "取消性别", "不设定性别")) {
            return ChatIntent.PET_GENDER_CANCEL;
        }
        if (contains(text, "确认设置", "确认性别", "就这样设置")) return ChatIntent.PET_GENDER_CONFIRM;
        if (contains(text, "你是弟弟", "就是弟弟", "做男孩子", "做男生", "你是男孩子", "你是男生",
            "你是妹妹", "就是妹妹", "做女孩子", "做女生", "你是女孩子", "你是女生")) {
            return ChatIntent.PET_GENDER_ASSIGNMENT;
        }
        if (contains(text, "是不是不喜欢我", "是不是不爱我", "不喜欢我了", "不爱我了", "讨厌我吗", "不要我了", "会离开我吗")) {
            return ChatIntent.RELATIONSHIP_REASSURANCE;
        }
        if (contains(text, "你爱我吗", "爱不爱我", "你喜欢我吗", "我对你重要吗", "你会想我吗", "在意我吗")) {
            return ChatIntent.RELATIONSHIP_AFFECTION;
        }
        if (contains(text, "我很难过", "我难过", "很难过", "我好累", "我很累", "我焦虑", "我害怕", "我不开心", "心情不好", "压力很大")) {
            return ChatIntent.USER_EMOTIONAL_SUPPORT;
        }
        if (contains(text, "什么时候回来", "几点回来", "多久回来", "还要多久才回来", "准备什么时候回")) {
            return ChatIntent.RETURN_TIMING;
        }
        if (contains(text, "你回来了吗", "你回来没有", "你已经回家了吗", "你已经回来了吗", "你是不是回来了", "是不是已经回来了", "还没回来吗", "回家没有")) {
            return ChatIntent.CURRENT_LOCATION;
        }
        if (contains(text, "回家吧", "回来吧", "回来陪我", "你回来", "别逛了", "快回来", "叫回来", "回家")) {
            return ChatIntent.RECALL_PET;
        }
        if (contains(text, "什么时候出发", "什么时候去", "几点走", "现在出发", "现在会出发", "等会儿去", "打算什么时候", "准备什么时候行动", "还要等多久")) {
            return ChatIntent.ACTION_TIMING;
        }
        if (EventQuestionSemanticKey.SAFETY.equals(EventQuestionSemanticKey.classify(text))) {
            return ChatIntent.CURRENT_EVENT;
        }
        if (contains(text, "可以去", "别去", "不要去", "别过去", "不要过去", "别走太远", "不要走太远", "早点回来", "你决定", "随你决定", "你留下", "让它留下", "你去看看")) {
            return ChatIntent.EVENT_ADVICE;
        }
        if (contains(text, "你喜欢做什么", "平时喜欢", "爱做什么")) return ChatIntent.PET_PREFERENCE;
        if (contains(text, "你在哪里", "你现在在哪里", "你在哪", "当前位置", "当前的位置", "现在的位置", "当前所在", "在哪儿", "什么地方", "跑去哪", "回家了吗", "还在外面")) {
            return ChatIntent.CURRENT_LOCATION;
        }
        if (contains(text, "心情怎么样", "心情如何", "心情好吗", "开心吗", "情绪怎么样", "现在感觉怎么样", "你感觉怎么样")) return ChatIntent.CURRENT_MOOD;
        if (contains(text, "在干嘛", "正在做什么", "现在做什么", "在做什么", "当前行为", "当前动作", "当前活动", "现在的行为", "现在的动作", "此刻在做", "正在干什么", "在睡觉", "累不累")) {
            return ChatIntent.CURRENT_ACTIVITY;
        }
        if (contains(text, "最近发生", "最近的事", "当前事件", "今天发生", "为什么想去", "为什么要去")) {
            return ChatIntent.CURRENT_EVENT;
        }
        if (contains(text, "最近经历", "共同回忆", "最近日记", "一起经历", "发现了什么", "去了哪里")) {
            return ChatIntent.RECENT_EXPERIENCE;
        }
        if (contains(text, "喜欢我摸你哪里", "喜欢摸你哪里", "我平时最喜欢摸你哪里", "最常摸你哪里", "触摸偏好")) {
            return ChatIntent.TOUCH_PREFERENCE_QUERY;
        }
        if (contains(text, "提醒我", "叫我起床", "喊我起床", "设闹钟", "定时叫醒")) return ChatIntent.REMINDER_REQUEST;
        if (contains(text, "记住", "记下来", "别忘了", "别记", "不要记", "不要再记", "删掉记忆", "忘掉", "你记得", "都保存了")) return ChatIntent.MEMORY_COMMAND;
        return ChatIntent.OPEN_COMPANION_CHAT;
    }

    private boolean contains(String value, String... candidates) {
        for (String candidate : candidates) if (value.contains(candidate)) return true;
        return false;
    }
}
