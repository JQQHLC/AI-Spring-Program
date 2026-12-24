package com.example.aispringboot.dto.command;

/**
 * AI 能力中心用的一段文本（情绪分析 / 危机评估 / 工具调用）。
 */
public record AiTextRequest(String text) {
}
