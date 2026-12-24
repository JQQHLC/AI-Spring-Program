package com.example.aispringboot.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RAG 门面：调用 Python 检索，整理成去重后的引用列表和可注入 Prompt 的上下文。
 * Python 不可用时返回空结果，调用方按“无资料”处理。
 */
@Service
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    private final AiAgentClient client;
    private final AgentProperties properties;

    public RagService(AiAgentClient client, AgentProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    public RagResult retrieve(String query) {
        return retrieve(query, properties.getTopK());
    }

    public RagResult retrieve(String query, int topK) {
        if (query == null || query.isBlank()) {
            return RagResult.empty();
        }
        int limit = Math.max(1, Math.min(10, topK));
        return client.retrieve(query, limit)
                .map(response -> toResult(response, limit))
                .orElseGet(RagResult::empty);
    }

    private RagResult toResult(AgentDtos.RetrieveResponse response, int limit) {
        List<AgentDtos.ReferencePayload> payloads =
                response.references() == null ? List.of() : response.references();

        Map<String, KnowledgeReference> unique = new LinkedHashMap<>();
        for (AgentDtos.ReferencePayload payload : payloads) {
            if (payload.articleId() == null || payload.articleId().isBlank()) {
                continue;
            }
            unique.putIfAbsent(payload.articleId(), new KnowledgeReference(
                    payload.articleId(),
                    payload.title(),
                    payload.categoryName(),
                    payload.score(),
                    payload.snippet()));
        }

        List<KnowledgeReference> references = unique.values().stream()
                .limit(limit)
                .toList();

        String context = response.context() == null ? "" : response.context().trim();
        if (context.length() > properties.getMaxContextChars()) {
            context = context.substring(0, properties.getMaxContextChars()) + "…";
        }

        log.debug("RAG 命中 {} 篇资料，上下文 {} 字", references.size(), context.length());
        return new RagResult(references, context);
    }

    /**
     * @param references 去重后的引用
     * @param context    已格式化的【资料N】文本，可直接拼进系统提示词
     */
    public record RagResult(List<KnowledgeReference> references, String context) {

        public static RagResult empty() {
            return new RagResult(List.of(), "");
        }

        public boolean isEmpty() {
            return references == null || references.isEmpty() || context == null || context.isBlank();
        }
    }
}
