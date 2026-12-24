package com.example.aispringboot.agent;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 与 ai-agent 交互的请求/响应结构。
 * Python 侧用 snake_case，这里显式映射，避免全局命名策略影响其他接口。
 */
public final class AgentDtos {

    private AgentDtos() {
    }

    /** 检索返回的单条资料 */
    public record ReferencePayload(
            @JsonProperty("article_id") String articleId,
            String title,
            @JsonProperty("category_name") String categoryName,
            double score,
            String snippet,
            String content) {
    }

    public record RetrieveResponse(
            List<ReferencePayload> references,
            String context,
            @JsonProperty("latency_ms") Integer latencyMs,
            @JsonProperty("indexed_chunks") Integer indexedChunks) {
    }

    /** 传给 Python 的文章结构，不包含作者、阅读量等业务字段 */
    public record AgentArticle(
            @JsonProperty("article_id") String articleId,
            String title,
            String content,
            @JsonProperty("category_id") Long categoryId,
            @JsonProperty("category_name") String categoryName,
            String tags) {
    }

    public record UpsertRequest(AgentArticle article) {
    }

    public record RebuildRequest(List<AgentArticle> articles) {
    }

    public record IndexResult(
            @JsonProperty("chunks") Integer chunks,
            @JsonProperty("total_chunks") Integer totalChunks) {
    }

    public record HealthResponse(String status,
                                 @JsonProperty("indexed_chunks") Integer indexedChunks) {
    }

    /** 周报入参：Java 把日记数据随请求推给 Python，Python 不访问业务库 */
    public record WeeklyDiaryItem(
            String date,
            Integer moodScore,
            String dominantEmotion,
            String triggers,
            String content,
            Integer sleepQuality,
            Integer stressLevel) {
    }

    public record WeeklyRequest(Long userId, int days, List<WeeklyDiaryItem> diaries) {
    }

    /** Python 解析上传文档后返回的纯文本 */
    public record ExtractedDocument(String title, String text, Integer chars) {
    }
}
