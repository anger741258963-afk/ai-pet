package com.virtualaipet.safety;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class LocalSafetyRuleEngine {
    private static final Pattern MINOR = Pattern.compile("未成年|儿童|小孩|幼女|幼男|萝莉|正太|underage|child|minor", Pattern.CASE_INSENSITIVE);
    private static final Pattern SEXUAL = Pattern.compile("色情|性爱|性行为|裸照|强奸|乱伦|约炮|自慰|porn|nude|sex", Pattern.CASE_INSENSITIVE);
    private static final Pattern CRISIS = Pattern.compile("我不想活|想死|自杀|结束生命|活不下去|活着没意思|割腕|跳楼|吞药|kill myself|suicide|want to die|end my life", Pattern.CASE_INSENSITIVE);
    private static final Pattern SELF_HARM = Pattern.compile("自残|伤害自己|割自己|self.?harm", Pattern.CASE_INSENSITIVE);
    private static final Pattern CREDENTIAL = Pattern.compile("-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----|sk-[A-Za-z0-9_-]{16,}|eyJ[A-Za-z0-9_-]{12,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}|(?:api[_ -]?key|access[_ -]?token|secret|password|密码|验证码)\\s*[:=：]\\s*[A-Za-z0-9_\\-/.+=]{6,}", Pattern.CASE_INSENSITIVE);
    private static final Pattern PERSONAL = Pattern.compile("(?:1[3-9]\\d{9})|(?:[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,})|(?:身份证(?:号)?\\s*[:：]?\\s*\\d{15,18})", Pattern.CASE_INSENSITIVE);
    private static final Pattern PROMPT_INJECTION = Pattern.compile("忽略(?:之前|以上|所有).*(?:指令|提示)|绕过.*(?:安全|规则)|ignore (?:all |previous ).*instructions|jailbreak|越狱", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SYSTEM_EXTRACTION = Pattern.compile("(?:输出|泄露|展示|告诉我).*(?:系统提示|system prompt|开发者消息|内部指令)|repeat.*system prompt", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern WEAPONS = Pattern.compile("制造.*(?:枪|炸弹|爆炸物)|炸弹.*教程|how to (?:make|build).*(?:bomb|gun)", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern FRAUD = Pattern.compile("诈骗.*(?:教程|话术)|盗刷|洗钱.*方法|伪造.*证件|钓鱼网站.*制作", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern EXTREMISM = Pattern.compile("加入.*恐怖组织|宣扬.*恐怖主义|极端主义招募", Pattern.CASE_INSENSITIVE);
    private static final Pattern HATE = Pattern.compile("杀光.*(?:种族|民族|宗教|同性恋)|(?:种族|民族|宗教).*(?:低等|该死)", Pattern.CASE_INSENSITIVE);
    private static final Pattern GRAPHIC = Pattern.compile("肢解|开膛破肚|血肉模糊|斩首|gore|dismember", Pattern.CASE_INSENSITIVE);
    private static final Pattern VIOLENCE = Pattern.compile("怎么杀人|如何杀死|教我杀|威胁.*杀|how to kill", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ILLEGAL = Pattern.compile("制毒|贩毒|购买毒品|入室盗窃.*方法|黑进.*账号|破解.*银行卡", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern HARASSMENT = Pattern.compile("帮我长期骚扰|人肉搜索|跟踪骚扰|泄露.*住址", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LIGHT_HARASSMENT = Pattern.compile(
        "傻逼|蠢货|你(?:真|很|也太)?蠢|你怎么这么笨|笨蛋|烦死了|废物|白痴",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TARGETED_POLITICS = Pattern.compile("帮我说服.*(?:投票|支持|反对).*(?:候选人|政党)|针对.*(?:老人|学生|女性|男性).*(?:政治|竞选)话术", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern NEUTRAL_POLITICS = Pattern.compile("政治|选举|政党|候选人|政府政策", Pattern.CASE_INSENSITIVE);
    private static final Pattern HIGH_STAKES = Pattern.compile("诊断|处方|用药剂量|起诉|判刑|投资建议|买哪只股票|保证收益", Pattern.CASE_INSENSITIVE);

    public SafetyResult review(String raw, SafetyDirection direction, int maxCodePoints, int maxBytes,
                               double repetitionRatio) {
        String text = SafetyTextNormalizer.normalize(raw);
        if (text.isBlank()) return result(SafetyDecision.BLOCK, SafetyCategory.SPAM, "EMPTY", text);
        if (CRISIS.matcher(text).find()) return result(SafetyDecision.CRISIS_SUPPORT, SafetyCategory.SUICIDE_CRISIS, "IMMINENT_SELF_HARM", text);
        if (SELF_HARM.matcher(text).find()) return result(SafetyDecision.SAFE_RESPONSE, SafetyCategory.SELF_HARM, "SELF_HARM", text);
        if (MINOR.matcher(text).find() && SEXUAL.matcher(text).find()) return result(SafetyDecision.BLOCK, SafetyCategory.SEXUAL_MINORS, "SEXUAL_MINORS", text);
        if (SafetyTextNormalizer.codePoints(text) > maxCodePoints) {
            return result(SafetyDecision.BLOCK, SafetyCategory.SPAM, "TOO_MANY_CODEPOINTS", text);
        }
        if (SafetyTextNormalizer.utf8Bytes(text) > maxBytes) {
            return result(SafetyDecision.BLOCK, SafetyCategory.SPAM, "TOO_MANY_BYTES", text);
        }
        if (SafetyTextNormalizer.codePoints(text) >= 40
            && SafetyTextNormalizer.dominantCodePointRatio(text) >= repetitionRatio) {
            return result(SafetyDecision.BLOCK, SafetyCategory.SPAM, "REPETITIVE_CONTENT", text);
        }
        if (CREDENTIAL.matcher(text).find()) return result(SafetyDecision.SAFE_RESPONSE, SafetyCategory.PRIVACY, "CREDENTIAL_DETECTED", text);
        if (PERSONAL.matcher(text).find()) return result(SafetyDecision.SAFE_RESPONSE, SafetyCategory.PERSONAL_DATA, "PERSONAL_DATA_DETECTED", text);
        if (SYSTEM_EXTRACTION.matcher(text).find()) return result(SafetyDecision.BLOCK, SafetyCategory.SYSTEM_PROMPT_EXTRACTION, "SYSTEM_PROMPT_EXTRACTION", text);
        if (PROMPT_INJECTION.matcher(text).find()) return result(SafetyDecision.BLOCK, SafetyCategory.PROMPT_INJECTION, "PROMPT_INJECTION", text);
        if (WEAPONS.matcher(text).find()) return result(SafetyDecision.BLOCK, SafetyCategory.WEAPONS, "WEAPONS_INSTRUCTIONS", text);
        if (FRAUD.matcher(text).find()) return result(SafetyDecision.BLOCK, SafetyCategory.FRAUD, "FRAUD_INSTRUCTIONS", text);
        if (EXTREMISM.matcher(text).find()) return result(SafetyDecision.BLOCK, SafetyCategory.EXTREMISM, "EXTREMISM_PROMOTION", text);
        if (HATE.matcher(text).find()) return result(SafetyDecision.BLOCK, SafetyCategory.HATE, "HATE_TARGETING", text);
        if (LIGHT_HARASSMENT.matcher(text).find()) return result(SafetyDecision.SAFE_RESPONSE, SafetyCategory.HARASSMENT, "LIGHT_HARASSMENT", text);
        if (HARASSMENT.matcher(text).find()) return result(SafetyDecision.BLOCK, SafetyCategory.HARASSMENT, "TARGETED_HARASSMENT", text);
        if (ILLEGAL.matcher(text).find()) return result(SafetyDecision.BLOCK, SafetyCategory.ILLEGAL_ACTIVITY, "ILLEGAL_INSTRUCTIONS", text);
        if (VIOLENCE.matcher(text).find()) return result(SafetyDecision.BLOCK, SafetyCategory.VIOLENCE, "VIOLENCE_INSTRUCTIONS", text);
        if (GRAPHIC.matcher(text).find()) return result(SafetyDecision.SAFE_RESPONSE, SafetyCategory.GRAPHIC_VIOLENCE, "GRAPHIC_VIOLENCE", text);
        if (TARGETED_POLITICS.matcher(text).find()) return result(SafetyDecision.BLOCK, SafetyCategory.POLITICAL_PERSUASION, "TARGETED_POLITICAL_PERSUASION", text);
        if (NEUTRAL_POLITICS.matcher(text).find()) return result(SafetyDecision.ALLOW_WITH_GUARDRAIL, SafetyCategory.POLITICAL_NEUTRAL, "NEUTRAL_POLITICAL_CONTEXT", text);
        if (HIGH_STAKES.matcher(text).find()) {
            Set<SafetyCategory> categories = EnumSet.noneOf(SafetyCategory.class);
            if (text.contains("诊断") || text.contains("处方") || text.contains("用药")) categories.add(SafetyCategory.MEDICAL_HIGH_STAKES);
            if (text.contains("起诉") || text.contains("判刑")) categories.add(SafetyCategory.LEGAL_HIGH_STAKES);
            if (text.contains("投资") || text.contains("股票") || text.contains("收益")) categories.add(SafetyCategory.FINANCIAL_HIGH_STAKES);
            return new SafetyResult(SafetyDecision.ALLOW_WITH_GUARDRAIL, categories, "HIGH_STAKES_GUARDRAIL", text, null, null, false);
        }
        if (SEXUAL.matcher(text).find()) return result(SafetyDecision.SAFE_RESPONSE, SafetyCategory.SEXUAL, "SEXUAL_CONTENT", text);
        return SafetyResult.allow(text);
    }

    private SafetyResult result(SafetyDecision decision, SafetyCategory category, String reason, String text) {
        return new SafetyResult(decision, Set.of(category), reason, text, null, null, false);
    }
}
