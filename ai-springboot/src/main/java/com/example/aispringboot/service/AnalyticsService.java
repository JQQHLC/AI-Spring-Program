package com.example.aispringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.aispringboot.dto.response.AnalyticsOverviewResponseDTO;
import com.example.aispringboot.entity.ConsultationMessage;
import com.example.aispringboot.entity.ConsultationSession;
import com.example.aispringboot.entity.EmotionDiary;
import com.example.aispringboot.entity.User;
import com.example.aispringboot.mapper.ConsultationMessageMapper;
import com.example.aispringboot.mapper.ConsultationSessionMapper;
import com.example.aispringboot.mapper.EmotionDiaryMapper;
import com.example.aispringboot.mapper.UserMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 后台数据看板统计。
 * 数据量不大（课程项目级别），所以统一把近 7 天的数据查出来在内存里聚合，
 * 避免写一堆方言 SQL。
 */
@Service
public class AnalyticsService {

    private static final int TREND_DAYS = 7;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MM-dd");

    @Resource
    private UserMapper userMapper;

    @Resource
    private EmotionDiaryMapper emotionDiaryMapper;

    @Resource
    private ConsultationSessionMapper consultationSessionMapper;

    @Resource
    private ConsultationMessageMapper consultationMessageMapper;

    public AnalyticsOverviewResponseDTO overview() {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(TREND_DAYS - 1L);
        LocalDateTime startTime = startDate.atStartOfDay();
        LocalDateTime todayStart = today.atStartOfDay();

        List<User> users = userMapper.selectList(new LambdaQueryWrapper<User>()
                .select(User::getId, User::getStatus, User::getCreatedAt));
        List<EmotionDiary> diaries = emotionDiaryMapper.selectList(new LambdaQueryWrapper<EmotionDiary>()
                .select(EmotionDiary::getId, EmotionDiary::getUserId, EmotionDiary::getDiaryDate,
                        EmotionDiary::getMoodScore, EmotionDiary::getCreatedAt)
                .ge(EmotionDiary::getDiaryDate, startDate));
        List<ConsultationSession> sessions = consultationSessionMapper.selectList(
                new LambdaQueryWrapper<ConsultationSession>()
                        .select(ConsultationSession::getId, ConsultationSession::getUserId,
                                ConsultationSession::getStartedAt)
                        .ge(ConsultationSession::getStartedAt, startTime));

        AnalyticsOverviewResponseDTO result = new AnalyticsOverviewResponseDTO();
        result.setSystemOverview(buildSystemOverview(users, diaries, sessions, today, todayStart));
        result.setConsultationStats(buildConsultationStats(sessions, startDate));
        result.setEmotionTrend(buildEmotionTrend(diaries, startDate));
        result.setUserActivity(buildUserActivity(users, diaries, sessions, startDate));
        return result;
    }

    private AnalyticsOverviewResponseDTO.SystemOverview buildSystemOverview(
            List<User> users, List<EmotionDiary> diaries, List<ConsultationSession> sessions,
            LocalDate today, LocalDateTime todayStart) {

        AnalyticsOverviewResponseDTO.SystemOverview overview = new AnalyticsOverviewResponseDTO.SystemOverview();

        overview.setTotalUsers((long) users.size());
        // 活跃用户：最近 7 天写过日记或发起过咨询的去重用户数
        Set<Long> activeUserIds = new HashSet<>();
        diaries.forEach(diary -> activeUserIds.add(diary.getUserId()));
        sessions.forEach(session -> activeUserIds.add(session.getUserId()));
        overview.setActiveUsers((long) activeUserIds.size());

        overview.setTotalDiaries(countAll(emotionDiaryMapper.selectCount(null)));
        overview.setTotalSessions(countAll(consultationSessionMapper.selectCount(null)));

        long todayDiaries = diaries.stream()
                .filter(diary -> today.equals(diary.getDiaryDate()))
                .count();
        overview.setTodayNewDiaries(todayDiaries);

        long todaySessions = sessions.stream()
                .filter(session -> session.getStartedAt() != null && !session.getStartedAt().isBefore(todayStart))
                .count();
        overview.setTodayNewSessions(todaySessions);

        overview.setAvgMoodScore(avgMoodScore());
        return overview;
    }

    private AnalyticsOverviewResponseDTO.ConsultationStats buildConsultationStats(
            List<ConsultationSession> sessions, LocalDate startDate) {

        AnalyticsOverviewResponseDTO.ConsultationStats stats = new AnalyticsOverviewResponseDTO.ConsultationStats();
        stats.setTotalSessions(countAll(consultationSessionMapper.selectCount(null)));

        // 没有会话时长字段，用“平均消息条数”粗略折算成分钟
        long totalMessages = countAll(consultationMessageMapper.selectCount(null));
        long totalSessions = stats.getTotalSessions() == null || stats.getTotalSessions() == 0
                ? 0 : stats.getTotalSessions();
        stats.setAvgDurationMinutes(totalSessions == 0 ? 0 : Math.max(1, totalMessages / totalSessions));

        Map<LocalDate, List<ConsultationSession>> byDay = sessions.stream()
                .filter(session -> session.getStartedAt() != null)
                .collect(Collectors.groupingBy(session -> session.getStartedAt().toLocalDate()));

        for (int i = 0; i < TREND_DAYS; i++) {
            LocalDate day = startDate.plusDays(i);
            List<ConsultationSession> daySessions = byDay.getOrDefault(day, List.of());
            AnalyticsOverviewResponseDTO.DailySessionStat stat = new AnalyticsOverviewResponseDTO.DailySessionStat();
            stat.setDate(day.format(DATE_FORMAT));
            stat.setSessionCount((long) daySessions.size());
            stat.setUserCount(daySessions.stream().map(ConsultationSession::getUserId).distinct().count());
            stats.getDailyTrend().add(stat);
        }
        return stats;
    }

    private List<AnalyticsOverviewResponseDTO.DailyEmotionStat> buildEmotionTrend(
            List<EmotionDiary> diaries, LocalDate startDate) {

        Map<LocalDate, List<EmotionDiary>> byDay = diaries.stream()
                .filter(diary -> diary.getDiaryDate() != null)
                .collect(Collectors.groupingBy(EmotionDiary::getDiaryDate));

        return java.util.stream.IntStream.range(0, TREND_DAYS)
                .mapToObj(i -> {
                    LocalDate day = startDate.plusDays(i);
                    List<EmotionDiary> dayDiaries = byDay.getOrDefault(day, List.of());
                    AnalyticsOverviewResponseDTO.DailyEmotionStat stat = new AnalyticsOverviewResponseDTO.DailyEmotionStat();
                    stat.setDate(day.format(DATE_FORMAT));
                    stat.setRecordCount((long) dayDiaries.size());
                    stat.setAvgMoodScore(dayDiaries.isEmpty() ? 0.0 : round1(dayDiaries.stream()
                            .map(EmotionDiary::getMoodScore)
                            .filter(java.util.Objects::nonNull)
                            .mapToInt(Integer::intValue)
                            .average()
                            .orElse(0)));
                    return stat;
                })
                .toList();
    }

    private List<AnalyticsOverviewResponseDTO.DailyActivityStat> buildUserActivity(
            List<User> users, List<EmotionDiary> diaries, List<ConsultationSession> sessions, LocalDate startDate) {

        Map<LocalDate, List<EmotionDiary>> diaryByDay = diaries.stream()
                .filter(diary -> diary.getDiaryDate() != null)
                .collect(Collectors.groupingBy(EmotionDiary::getDiaryDate));
        Map<LocalDate, List<ConsultationSession>> sessionByDay = sessions.stream()
                .filter(session -> session.getStartedAt() != null)
                .collect(Collectors.groupingBy(session -> session.getStartedAt().toLocalDate()));

        return java.util.stream.IntStream.range(0, TREND_DAYS)
                .mapToObj(i -> {
                    LocalDate day = startDate.plusDays(i);
                    Set<Long> diaryUsers = diaryByDay.getOrDefault(day, List.of()).stream()
                            .map(EmotionDiary::getUserId).collect(Collectors.toSet());
                    Set<Long> consultationUsers = sessionByDay.getOrDefault(day, List.of()).stream()
                            .map(ConsultationSession::getUserId).collect(Collectors.toSet());

                    Set<Long> activeUsers = new HashSet<>(diaryUsers);
                    activeUsers.addAll(consultationUsers);

                    long newUsers = users.stream()
                            .filter(user -> user.getCreatedAt() != null
                                    && user.getCreatedAt().toLocalDate().equals(day))
                            .count();

                    AnalyticsOverviewResponseDTO.DailyActivityStat stat = new AnalyticsOverviewResponseDTO.DailyActivityStat();
                    stat.setDate(day.format(DATE_FORMAT));
                    stat.setActiveUsers((long) activeUsers.size());
                    stat.setNewUsers(newUsers);
                    stat.setDiaryUsers((long) diaryUsers.size());
                    stat.setConsultationUsers((long) consultationUsers.size());
                    return stat;
                })
                .toList();
    }

    /**
     * 全站平均情绪评分（保留 1 位小数）。
     */
    private Double avgMoodScore() {
        QueryWrapper<EmotionDiary> wrapper = new QueryWrapper<>();
        wrapper.select("IFNULL(AVG(mood_score), 0) AS avg_mood");
        List<Object> values = emotionDiaryMapper.selectObjs(wrapper);
        if (values == null || values.isEmpty() || values.get(0) == null) {
            return 0.0;
        }
        return round1(((Number) values.get(0)).doubleValue());
    }

    private long countAll(Long count) {
        return count == null ? 0L : count;
    }

    private double round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
