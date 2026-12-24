package com.example.aispringboot.dto.response;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 后台数据看板返回结构，字段与 dashboard.vue 的取值一一对应。
 */
@Data
public class AnalyticsOverviewResponseDTO {

    /** 顶部四张卡片 */
    private SystemOverview systemOverview;

    /** 咨询会话统计 + 趋势 */
    private ConsultationStats consultationStats;

    /** 情绪趋势 */
    private List<DailyEmotionStat> emotionTrend = new ArrayList<>();

    /** 用户活跃度趋势 */
    private List<DailyActivityStat> userActivity = new ArrayList<>();

    @Data
    public static class SystemOverview {
        private Long totalUsers;
        private Long activeUsers;
        private Long totalDiaries;
        private Long todayNewDiaries;
        private Long totalSessions;
        private Long todayNewSessions;
        private Double avgMoodScore;
    }

    @Data
    public static class ConsultationStats {
        private Long totalSessions;
        /** 平均时长(分钟)，按每条消息约1分钟估算 */
        private Long avgDurationMinutes;
        private List<DailySessionStat> dailyTrend = new ArrayList<>();
    }

    @Data
    public static class DailySessionStat {
        private String date;
        private Long sessionCount;
        private Long userCount;
    }

    @Data
    public static class DailyEmotionStat {
        private String date;
        private Double avgMoodScore;
        private Long recordCount;
    }

    @Data
    public static class DailyActivityStat {
        private String date;
        private Long activeUsers;
        private Long newUsers;
        private Long diaryUsers;
        private Long consultationUsers;
    }
}
