package com.example.aispringboot.agent;

import java.util.List;

/**
 * 流式对话事件：控制器把它翻译成 SSE 的 meta / message / error / done。
 */
public record ChatStreamEvent(Type type, String content, List<KnowledgeReference> references,
                              String error, int riskLevel) {

    public enum Type {
        /** 正文开始前推送引用来源与风险等级 */
        META,
        /** 正文片段 */
        TOKEN,
        /** 错误 */
        ERROR
    }

    public static ChatStreamEvent meta(List<KnowledgeReference> references, int riskLevel) {
        return new ChatStreamEvent(Type.META, null, references, null, riskLevel);
    }

    public static ChatStreamEvent token(String content) {
        return new ChatStreamEvent(Type.TOKEN, content, List.of(), null, 0);
    }

    public static ChatStreamEvent error(String message) {
        return new ChatStreamEvent(Type.ERROR, null, List.of(), message, 0);
    }
}
