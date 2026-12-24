package com.example.aispringboot.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.aispringboot.emotion.CrisisAssessment;
import com.example.aispringboot.emotion.EmotionRuleEngine;
import com.example.aispringboot.entity.EmotionDiary;
import com.example.aispringboot.mapper.EmotionDiaryMapper;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 对话中可被模型调用的工具。
 *
 * 安全约定：userId 由构造时从 JWT 解析注入，**绝不作为工具参数**，
 * 避免模型幻觉出一个 userId 去读别人的数据。
 */
public class PsychologicalTools {

    private final Long userId;
    private final RagService ragService;
    private final EmotionRuleEngine ruleEngine;
    private final EmotionDiaryMapper emotionDiaryMapper;

    public PsychologicalTools(Long userId,
                              RagService ragService,
                              EmotionRuleEngine ruleEngine,
                              EmotionDiaryMapper emotionDiaryMapper) {
        this.userId = userId;
        this.ragService = ragService;
        this.ruleEngine = ruleEngine;
        this.emotionDiaryMapper = emotionDiaryMapper;
    }

    @Tool(description = "检索心理健康知识库，返回最相关的文章片段。用户询问怎么办、如何调节、某个心理概念时使用。")
    public String searchKnowledge(
            @ToolParam(description = "检索关键词，尽量概括用户的问题，例如：焦虑 失眠") String query) {
        RagService.RagResult result = ragService.retrieve(query);
        if (result == null || result.isEmpty()) {
            return "知识库没有检索到相关资料。请基于通用心理学常识回答，并说明这不是专业诊断。";
        }
        StringBuilder builder = new StringBuilder("知识库检索结果：\n");
        int index = 1;
        for (KnowledgeReference reference : result.references()) {
            builder.append("[").append(index++).append("] 《").append(reference.title()).append("》: ")
                    .append(reference.snippet()).append("\n");
        }
        return builder.toString();
    }

    @Tool(description = "查询当前用户最近 N 天的情绪日记趋势，用于回答“我最近情绪怎么样”“帮我复盘一下”这类问题。")
    public String emotionTrend(
            @ToolParam(description = "统计天数，1 到 30 之间") int days) {
        int range = Math.max(1, Math.min(30, days));
        LocalDate since = LocalDate.now().minusDays(range);
        List<EmotionDiary> diaries = emotionDiaryMapper.selectList(
                new LambdaQueryWrapper<EmotionDiary>()
                        .eq(EmotionDiary::getUserId, userId)
                        .ge(EmotionDiary::getDiaryDate, since)
                        .orderByDesc(EmotionDiary::getDiaryDate)
                        .last("limit 30"));

        if (diaries == null || diaries.isEmpty()) {
            return "最近 " + range + " 天没有情绪日记记录。";
        }

        double average = diaries.stream()
                .filter(item -> item.getMoodScore() != null)
                .mapToInt(EmotionDiary::getMoodScore)
                .average()
                .orElse(0);

        String topEmotion = diaries.stream()
                .map(EmotionDiary::getDominantEmotion)
                .filter(item -> item != null && !item.isBlank())
                .collect(Collectors.groupingBy(item -> item, Collectors.counting()))
                .entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("未标注");

        StringBuilder builder = new StringBuilder();
        builder.append("最近 ").append(range).append(" 天共 ").append(diaries.size())
                .append(" 条记录，平均情绪分 ").append(String.format("%.1f", average))
                .append("，出现最多的情绪是「").append(topEmotion).append("」。\n最近记录：\n");
        diaries.stream().limit(5).forEach(item -> builder
                .append(item.getDiaryDate()).append(" 分数 ").append(item.getMoodScore())
                .append(" ").append(item.getDominantEmotion() == null ? "" : item.getDominantEmotion())
                .append("\n"));
        return builder.toString();
    }

    @Tool(description = "评估一段文本的心理危机风险等级，返回 0-3 和命中的关键词。遇到绝望、自伤、自杀等表达时使用。")
    public String assessRisk(@ToolParam(description = "需要评估的文本") String text) {
        CrisisAssessment assessment = ruleEngine.assess(text);
        String advice = switch (assessment.level()) {
            case 3 -> "这是高风险信号，请在回复中优先表达关心，并明确建议联系学校心理咨询中心或拨打 12356 心理援助热线。";
            case 2 -> "建议温和地建议预约学校心理咨询，不要评判或说教。";
            case 1 -> "保持关注，先共情再给建议。";
            default -> "风险较低，正常陪伴即可。";
        };
        return "riskLevel=" + assessment.level()
                + "，关键词=" + assessment.keywords()
                + "，说明=" + assessment.description()
                + "。" + advice;
    }
}
