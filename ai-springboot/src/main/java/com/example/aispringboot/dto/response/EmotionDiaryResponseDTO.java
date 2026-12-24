package com.example.aispringboot.dto.response;

import com.example.aispringboot.common.TimeFormatter;
import com.example.aispringboot.entity.EmotionDiary;
import lombok.Data;

/**
 * 情绪日记的返回结构。
 * 与前端 emotional.vue / emotionDiary.vue 的字段一一对应，时间统一是字符串。
 */
@Data
public class EmotionDiaryResponseDTO {

    private Long id;

    private Long userId;

    /** 用户名，后台列表展示用 */
    private String username;

    /** 昵称，后台列表头像展示用 */
    private String nickname;

    private String diaryDate;

    private Integer moodScore;

    private String dominantEmotion;

    private String emotionTriggers;

    private String diaryContent;

    private Integer sleepQuality;

    private Integer stressLevel;

    /** AI情绪分析结果，原样返回 JSON 字符串，前端自己 parse */
    private String aiEmotionAnalysis;

    private String aiAnalysisUpdatedAt;

    private String createdAt;

    private String updatedAt;

    public static EmotionDiaryResponseDTO from(EmotionDiary diary) {
        if (diary == null) {
            return null;
        }
        EmotionDiaryResponseDTO dto = new EmotionDiaryResponseDTO();
        dto.setId(diary.getId());
        dto.setUserId(diary.getUserId());
        dto.setDiaryDate(TimeFormatter.format(diary.getDiaryDate()));
        dto.setMoodScore(diary.getMoodScore());
        dto.setDominantEmotion(diary.getDominantEmotion());
        dto.setEmotionTriggers(diary.getEmotionTriggers());
        dto.setDiaryContent(diary.getDiaryContent());
        dto.setSleepQuality(diary.getSleepQuality());
        dto.setStressLevel(diary.getStressLevel());
        dto.setAiEmotionAnalysis(diary.getAiEmotionAnalysis());
        dto.setAiAnalysisUpdatedAt(TimeFormatter.format(diary.getAiAnalysisUpdatedAt()));
        dto.setCreatedAt(TimeFormatter.format(diary.getCreatedAt()));
        dto.setUpdatedAt(TimeFormatter.format(diary.getUpdatedAt()));
        return dto;
    }
}
