package com.example.aispringboot.emotion;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 本地规则引擎：不依赖大模型，保证 Python / LLM 不可用时情绪花园和危机兜底仍然可用。
 * 它不是诊断工具，只做关键词级别的粗筛，最终结论由专业人员判断。
 */
@Component
public class EmotionRuleEngine {

    private static final Map<String, List<String>> EMOTION_WORDS = new LinkedHashMap<>();

    static {
        EMOTION_WORDS.put("焦虑", List.of(
                "焦虑", "紧张", "担心", "心慌", "心跳", "不安", "害怕", "压力", "考试", "失眠", "睡不着"));
        EMOTION_WORDS.put("悲伤", List.of(
                "难过", "伤心", "哭", "失落", "失恋", "分手", "孤独", "想家", "低落", "委屈", "没意思"));
        EMOTION_WORDS.put("愤怒", List.of(
                "生气", "愤怒", "烦", "讨厌", "不公平", "吵架", "矛盾", "气死", "憋屈"));
        EMOTION_WORDS.put("疲惫", List.of(
                "累", "疲惫", "没力气", "熬夜", "困", "撑不住", "好累", "精疲力尽"));
        EMOTION_WORDS.put("开心", List.of(
                "开心", "高兴", "快乐", "兴奋", "幸福", "顺利", "考上", "好消息", "满足"));
        EMOTION_WORDS.put("平静", List.of(
                "平静", "还行", "一般", "正常", "还好", "没什么", "挺好的"));
    }

    private static final Set<String> NEGATIVE_EMOTIONS =
            Set.of("焦虑", "悲伤", "愤怒", "疲惫");

    private static final List<String> CRISIS_WORDS = List.of(
            "自杀", "自残", "不想活", "结束生命", "活着没意思", "去死", "割腕", "跳楼", "轻生");
    private static final List<String> WARNING_WORDS = List.of(
            "绝望", "崩溃", "撑不下去", "没有意义", "伤害自己", "活不下去", "解脱");
    private static final List<String> ATTENTION_WORDS = List.of(
            "失眠", "痛苦", "难受", "压力大", "焦虑", "抑郁", "想哭");

    public EmotionSnapshot analyze(String text) {
        String content = text == null ? "" : text;
        CrisisAssessment crisis = assess(content);

        String emotion = "平静";
        int bestHits = 0;
        Set<String> keywords = new LinkedHashSet<>();
        for (Map.Entry<String, List<String>> entry : EMOTION_WORDS.entrySet()) {
            int hits = 0;
            for (String word : entry.getValue()) {
                if (content.contains(word)) {
                    hits++;
                    keywords.add(word);
                }
            }
            if (hits > bestHits) {
                bestHits = hits;
                emotion = entry.getKey();
            }
        }

        // 危机文本里往往没有情绪词，不能显示成「平静」
        if (crisis.level() >= 2 && "平静".equals(emotion)) {
            emotion = "悲伤";
        }

        boolean negative = NEGATIVE_EMOTIONS.contains(emotion);
        int score;
        if (negative) {
            score = Math.max(15, 50 - bestHits * 8);
        } else if ("开心".equals(emotion)) {
            score = Math.min(90, 55 + bestHits * 8);
        } else {
            score = 50;
        }
        score = Math.min(score, ceilingForRisk(crisis.level()));

        List<String> improvement = improvementFor(emotion, crisis.level());
        return new EmotionSnapshot(
                emotion,
                score,
                score < 45 || crisis.level() >= 2,
                crisis.level(),
                keywords.stream().limit(8).toList(),
                suggestionFor(emotion, crisis),
                iconFor(emotion),
                emotion,
                crisis.description(),
                improvement,
                "rule");
    }

    public CrisisAssessment assess(String text) {
        String content = text == null ? "" : text;

        List<String> crisis = matched(content, CRISIS_WORDS);
        if (!crisis.isEmpty()) {
            return new CrisisAssessment(3, crisis, "检测到高风险表达，请立即联系专业帮助");
        }
        List<String> warning = matched(content, WARNING_WORDS);
        if (!warning.isEmpty()) {
            return new CrisisAssessment(2, warning, "近期状态较重，建议尽快预约心理咨询");
        }
        List<String> attention = matched(content, ATTENTION_WORDS);
        if (!attention.isEmpty()) {
            return new CrisisAssessment(1, attention, "需要关注");
        }
        return CrisisAssessment.normal();
    }

    private List<String> matched(String content, List<String> words) {
        List<String> result = new ArrayList<>();
        for (String word : words) {
            if (content.contains(word)) {
                result.add(word);
            }
        }
        return result;
    }

    private int ceilingForRisk(int riskLevel) {
        return switch (riskLevel) {
            case 3 -> 15;
            case 2 -> 30;
            case 1 -> 45;
            default -> 100;
        };
    }

    private String iconFor(String emotion) {
        return switch (emotion) {
            case "焦虑" -> "😰";
            case "悲伤" -> "😢";
            case "愤怒" -> "😠";
            case "疲惫" -> "😪";
            case "开心" -> "😊";
            default -> "😐";
        };
    }

    private String suggestionFor(String emotion, CrisisAssessment crisis) {
        if (crisis.level() >= 3) {
            return "我很在意你现在的安全。请立刻联系学校心理咨询中心，或拨打全国心理援助热线 12356；"
                    + "如果身边有人，请让对方陪着你。";
        }
        if (crisis.level() == 2) {
            return "你现在的状态听起来很不容易，建议尽快预约学校心理咨询，别一个人硬撑。";
        }
        return switch (emotion) {
            case "焦虑" -> "先做几轮缓慢呼吸，把担心的事写下来，再挑一件现在就能做的小事。";
            case "悲伤" -> "允许自己难过，找一个信任的人说说；如果持续两周以上，建议预约心理咨询。";
            case "愤怒" -> "先离开冲突现场十分钟，等身体反应降下来再沟通。";
            case "疲惫" -> "今晚优先保证睡眠，允许自己少做一件事。";
            case "开心" -> "把这份开心记下来，它是你以后可以调用的心理资源。";
            default -> "保持规律作息，给情绪留一点观察空间。";
        };
    }

    private List<String> improvementFor(String emotion, int riskLevel) {
        if (riskLevel >= 3) {
            return List.of("立即联系学校心理咨询中心", "拨打 12356 心理援助热线", "让可信任的人陪着你");
        }
        if (riskLevel == 2) {
            return List.of("尽快预约学校心理咨询", "告诉一个信任的人", "记录今天的情绪");
        }
        return switch (emotion) {
            case "焦虑" -> List.of("4-7-8 呼吸 3 轮", "把担心写成清单", "先完成一件 5 分钟能做完的小事");
            case "悲伤" -> List.of("找信任的人聊 15 分钟", "写下今天的一件小确幸", "出门走 10 分钟");
            case "愤怒" -> List.of("暂时离开现场", "用冷水洗把脸", "把想说的话先写下来再决定说不说");
            case "疲惫" -> List.of("今晚提前 30 分钟睡", "减少一项非必要安排", "做 5 分钟拉伸");
            case "开心" -> List.of("记录这份开心", "分享给一个朋友", "做一件延续好心情的小事");
            default -> List.of("保持规律作息", "适当运动", "和朋友聊聊天");
        };
    }
}
