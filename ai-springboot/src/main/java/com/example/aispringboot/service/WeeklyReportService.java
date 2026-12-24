package com.example.aispringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.aispringboot.agent.AgentDtos;
import com.example.aispringboot.agent.AiAgentClient;
import com.example.aispringboot.entity.EmotionDiary;
import com.example.aispringboot.exception.BusinessException;
import com.example.aispringboot.mapper.EmotionDiaryMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 周报：Java 只负责取数和鉴权，生成交给 Python 的 LangGraph 工作流。
 */
@Service
public class WeeklyReportService {

    private final EmotionDiaryMapper emotionDiaryMapper;
    private final AiAgentClient agentClient;

    public WeeklyReportService(EmotionDiaryMapper emotionDiaryMapper, AiAgentClient agentClient) {
        this.emotionDiaryMapper = emotionDiaryMapper;
        this.agentClient = agentClient;
    }

    public Map<String, Object> generate(Long userId, int days) {
        int range = Math.max(1, Math.min(30, days));
        LocalDate since = LocalDate.now().minusDays(range);

        List<EmotionDiary> diaries = emotionDiaryMapper.selectList(
                new LambdaQueryWrapper<EmotionDiary>()
                        .eq(EmotionDiary::getUserId, userId)
                        .ge(EmotionDiary::getDiaryDate, since)
                        .orderByDesc(EmotionDiary::getDiaryDate)
                        .last("limit 60"));

        List<AgentDtos.WeeklyDiaryItem> items = diaries.stream().map(this::toItem).toList();
        return agentClient.weeklyReport(userId, range, items)
                .orElseThrow(() -> new BusinessException("智能服务暂不可用，请确认 ai-agent 已启动"));
    }

    private AgentDtos.WeeklyDiaryItem toItem(EmotionDiary diary) {
        return new AgentDtos.WeeklyDiaryItem(
                diary.getDiaryDate() == null ? null : diary.getDiaryDate().toString(),
                diary.getMoodScore(),
                diary.getDominantEmotion(),
                diary.getEmotionTriggers(),
                diary.getDiaryContent(),
                diary.getSleepQuality(),
                diary.getStressLevel());
    }
}
