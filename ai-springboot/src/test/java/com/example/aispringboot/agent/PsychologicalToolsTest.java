package com.example.aispringboot.agent;

import com.example.aispringboot.emotion.EmotionRuleEngine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PsychologicalToolsTest {

    private final PsychologicalTools tools =
            new PsychologicalTools(1L, null, new EmotionRuleEngine(), null);

    @Test
    void assessRiskFlagsCrisis() {
        String result = tools.assessRisk("我真的不想活了");
        assertTrue(result.contains("riskLevel=3"), result);
        assertTrue(result.contains("12356"), result);
    }

    @Test
    void assessRiskKeepsNormalTextLow() {
        String result = tools.assessRisk("今天在图书馆待了一下午");
        assertTrue(result.contains("riskLevel=0"), result);
    }
}
