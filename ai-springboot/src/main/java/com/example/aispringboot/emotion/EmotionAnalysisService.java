package com.example.aispringboot.emotion;

import cn.hutool.json.JSONUtil;
import com.example.aispringboot.agent.AiAgentClient;
import com.example.aispringboot.entity.ConsultationSession;
import com.example.aispringboot.mapper.ConsultationSessionMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;

/**
 * 情绪分析：本地规则即时出结果（保证可用），再异步交给 Python / LLM 精修。
 * Python 不可用或没有 API key 时，规则结果就是最终结果。
 */
@Service
public class EmotionAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(EmotionAnalysisService.class);

    private final EmotionRuleEngine ruleEngine;
    private final ConsultationSessionMapper sessionMapper;
    private final AiAgentClient agentClient;
    private final Executor executor;

    public EmotionAnalysisService(EmotionRuleEngine ruleEngine,
                                  ConsultationSessionMapper sessionMapper,
                                  AiAgentClient agentClient,
                                  @Qualifier("agentSyncExecutor") Executor executor) {
        this.ruleEngine = ruleEngine;
        this.sessionMapper = sessionMapper;
        this.agentClient = agentClient;
        this.executor = executor;
    }

    public CrisisAssessment assess(String text) {
        return ruleEngine.assess(text);
    }

    /**
     * 同步算出规则快照并落库，保证流式结束后前端立刻能读到。
     */
    public EmotionSnapshot analyzeAndSaveQuick(Long sessionId, String text) {
        EmotionSnapshot snapshot = ruleEngine.analyze(text);
        save(sessionId, snapshot);
        return snapshot;
    }

    /**
     * 异步用 LLM 精修，成功后覆盖快照；风险等级不允许低于本地规则的结果。
     */
    public void refineAsync(Long sessionId, String text, int baselineRisk) {
        if (text == null || text.isBlank()) {
            return;
        }
        executor.execute(() -> {
            try {
                Optional<EmotionSnapshot> refined = agentClient.analyzeEmotion(text);
                if (refined.isEmpty()) {
                    return;
                }
                EmotionSnapshot snapshot = refined.get();
                if (!"llm".equalsIgnoreCase(snapshot.source())) {
                    return;
                }
                if (snapshot.riskLevel() < baselineRisk) {
                    return;
                }
                save(sessionId, snapshot);
                log.info("情绪快照已由 LLM 精修 session={} risk={}", sessionId, snapshot.riskLevel());
            } catch (Exception e) {
                log.debug("LLM 情绪精修失败，保留规则结果：{}", e.getMessage());
            }
        });
    }

    private void save(Long sessionId, EmotionSnapshot snapshot) {
        if (sessionId == null) {
            return;
        }
        try {
            ConsultationSession session = sessionMapper.selectById(sessionId);
            if (session == null) {
                return;
            }
            session.setLastEmotionAnalysis(toJson(snapshot));
            session.setLastEmotionUpdatedAt(LocalDateTime.now());
            sessionMapper.updateById(session);
        } catch (Exception e) {
            log.warn("保存情绪快照失败 session={}：{}", sessionId, e.getMessage());
        }
    }

    /**
     * 显式转成 Map 再序列化：Hutool 对 record 的支持不稳定，而 Boot 4 默认不再暴露 ObjectMapper Bean。
     */
    private String toJson(EmotionSnapshot snapshot) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("primaryEmotion", snapshot.primaryEmotion());
        map.put("emotionScore", snapshot.emotionScore());
        map.put("isNegative", snapshot.isNegative());
        map.put("riskLevel", snapshot.riskLevel());
        map.put("keywords", snapshot.keywords());
        map.put("suggestion", snapshot.suggestion());
        map.put("icon", snapshot.icon());
        map.put("label", snapshot.label());
        map.put("riskDescription", snapshot.riskDescription());
        map.put("improvementSuggestions", snapshot.improvementSuggestions());
        map.put("source", snapshot.source());
        return JSONUtil.toJsonStr(map);
    }
}
