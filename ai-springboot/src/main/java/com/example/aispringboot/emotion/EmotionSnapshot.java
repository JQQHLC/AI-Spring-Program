package com.example.aispringboot.emotion;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 一次情绪分析的快照，字段与前端「情绪花园」以及
 * consultation_session.last_emotion_analysis 里的 JSON 完全对齐。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EmotionSnapshot(
        String primaryEmotion,
        int emotionScore,
        @JsonProperty("isNegative") boolean isNegative,
        int riskLevel,
        List<String> keywords,
        String suggestion,
        String icon,
        String label,
        String riskDescription,
        List<String> improvementSuggestions,
        String source) {
}
