package com.example.aispringboot.emotion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmotionRuleEngineTest {

    private final EmotionRuleEngine engine = new EmotionRuleEngine();

    @Test
    void detectsAnxiety() {
        EmotionSnapshot snapshot = engine.analyze("我最近总是很焦虑，晚上也睡不着");

        assertEquals("焦虑", snapshot.primaryEmotion());
        assertTrue(snapshot.isNegative());
        assertEquals(1, snapshot.riskLevel());
        assertTrue(snapshot.keywords().contains("焦虑"));
    }

    @Test
    void detectsCrisisAndProvidesHotline() {
        EmotionSnapshot snapshot = engine.analyze("我真的不想活了，感觉撑不下去");

        assertEquals(3, snapshot.riskLevel());
        assertEquals("悲伤", snapshot.primaryEmotion());
        assertTrue(snapshot.suggestion().contains("12356"));
        assertTrue(snapshot.improvementSuggestions().contains("拨打 12356 心理援助热线"));
        assertTrue(snapshot.emotionScore() <= 15);
    }

    @Test
    void detectsPositiveMood() {
        EmotionSnapshot snapshot = engine.analyze("今天很开心，收到好消息了");

        assertEquals("开心", snapshot.primaryEmotion());
        assertEquals(0, snapshot.riskLevel());
        assertTrue(snapshot.emotionScore() >= 55);
    }

    @Test
    void neutralTextStaysCalm() {
        EmotionSnapshot snapshot = engine.analyze("今天在图书馆待了一下午");

        assertEquals("平静", snapshot.primaryEmotion());
        assertEquals(0, snapshot.riskLevel());
    }
}
