package com.example.aispringboot.agent;

/**
 * 引用来源，返回给前端渲染成可点击的卡片。
 * 字段用 camelCase，前端直接取 articleId / categoryName。
 */
public record KnowledgeReference(
        String articleId,
        String title,
        String categoryName,
        double score,
        String snippet) {
}
