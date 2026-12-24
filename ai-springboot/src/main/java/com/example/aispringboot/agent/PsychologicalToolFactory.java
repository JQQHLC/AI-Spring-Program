package com.example.aispringboot.agent;

import com.example.aispringboot.emotion.EmotionRuleEngine;
import com.example.aispringboot.mapper.EmotionDiaryMapper;
import org.springframework.stereotype.Service;

/**
 * 每次请求生成一份工具集，把 userId 绑定进工具，避免模型越权。
 */
@Service
public class PsychologicalToolFactory {

    private final RagService ragService;
    private final EmotionRuleEngine ruleEngine;
    private final EmotionDiaryMapper emotionDiaryMapper;

    public PsychologicalToolFactory(RagService ragService,
                                    EmotionRuleEngine ruleEngine,
                                    EmotionDiaryMapper emotionDiaryMapper) {
        this.ragService = ragService;
        this.ruleEngine = ruleEngine;
        this.emotionDiaryMapper = emotionDiaryMapper;
    }

    public PsychologicalTools forUser(Long userId) {
        return new PsychologicalTools(userId, ragService, ruleEngine, emotionDiaryMapper);
    }
}
