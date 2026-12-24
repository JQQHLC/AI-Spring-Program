package com.example.aispringboot.agent;

import com.example.aispringboot.emotion.EmotionSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 调用 Python 智能层。
 *
 * 设计原则：
 * 1. 检索超时很短（默认 900ms），失败立即返回空结果，不阻塞对话；
 * 2. 建索引超时较长，且由独立线程池异步执行；
 * 3. 任何失败只记日志，绝不把异常抛给业务层。
 */
@Component
public class AiAgentClient {

    private static final Logger log = LoggerFactory.getLogger(AiAgentClient.class);

    private final AgentProperties properties;
    private final RestClient retrieveClient;
    private final RestClient indexClient;
    private final RestClient workflowClient;

    public AiAgentClient(AgentProperties properties) {
        this.properties = properties;
        this.retrieveClient = buildClient(properties.getTimeoutMs());
        this.indexClient = buildClient(properties.getIndexTimeoutMs());
        this.workflowClient = buildClient(properties.getWorkflowTimeoutMs());
    }

    private RestClient buildClient(int readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        return RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(factory)
                .defaultHeader("X-Service-Token", properties.getToken())
                .build();
    }

    public Optional<AgentDtos.RetrieveResponse> retrieve(String query, int topK) {
        if (!properties.isEnabled()) {
            return Optional.empty();
        }
        try {
            AgentDtos.RetrieveResponse response = retrieveClient.post()
                    .uri("/v1/retrieve")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("query", query, "top_k", topK))
                    .retrieve()
                    .body(AgentDtos.RetrieveResponse.class);
            return Optional.ofNullable(response);
        } catch (Exception e) {
            log.warn("ai-agent 检索失败，本次降级为无 RAG 回答：{}", e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * 让 Python 用 LLM 做结构化情绪分析；没有 key 时 Python 会退回规则结果。
     */
    public Optional<EmotionSnapshot> analyzeEmotion(String text) {
        if (!properties.isEnabled()) {
            return Optional.empty();
        }
        try {
            EmotionSnapshot snapshot = indexClient.post()
                    .uri("/v1/emotion/analyze")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("text", text))
                    .retrieve()
                    .body(EmotionSnapshot.class);
            return Optional.ofNullable(snapshot);
        } catch (Exception e) {
            log.debug("ai-agent 情绪分析失败：{}", e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * 让 Python 用 LangGraph 跑周报工作流。
     */
    public Optional<Map<String, Object>> weeklyReport(Long userId, int days,
                                                      List<AgentDtos.WeeklyDiaryItem> diaries) {
        if (!properties.isEnabled()) {
            return Optional.empty();
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> report = workflowClient.post()
                    .uri("/v1/workflow/weekly")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new AgentDtos.WeeklyRequest(userId, days, diaries))
                    .retrieve()
                    .body(Map.class);
            return Optional.ofNullable(report);
        } catch (Exception e) {
            log.warn("ai-agent 周报生成失败：{}", e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * 把上传的文档交给 Python 解析成纯文本（PDF / DOCX / TXT / MD）。
     */
    public Optional<AgentDtos.ExtractedDocument> extractDocument(String filename, byte[] bytes) {
        if (!properties.isEnabled()) {
            return Optional.empty();
        }
        try {
            MultipartBodyBuilder builder = new MultipartBodyBuilder();
            builder.part("file", new ByteArrayResource(bytes) {
                @Override
                public String getFilename() {
                    return filename;
                }
            });
            AgentDtos.ExtractedDocument document = indexClient.post()
                    .uri("/v1/document/extract")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(builder.build())
                    .retrieve()
                    .body(AgentDtos.ExtractedDocument.class);
            return Optional.ofNullable(document);
        } catch (Exception e) {
            log.warn("ai-agent 文档解析失败 file={}：{}", filename, e.getMessage());
            return Optional.empty();
        }
    }

    public boolean upsert(AgentDtos.AgentArticle article) {
        if (!properties.isEnabled()) {
            return false;
        }
        try {
            indexClient.post()
                    .uri("/v1/index/upsert")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new AgentDtos.UpsertRequest(article))
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception e) {
            log.warn("ai-agent 索引同步失败 article={}：{}", article.articleId(), e.getMessage());
            return false;
        }
    }

    public boolean delete(String articleId) {
        if (!properties.isEnabled()) {
            return false;
        }
        try {
            indexClient.delete()
                    .uri("/v1/index/{articleId}", articleId)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception e) {
            log.warn("ai-agent 索引删除失败 article={}：{}", articleId, e.getMessage());
            return false;
        }
    }

    /**
     * 全量重建索引，返回写入的块数；失败返回 -1。
     */
    public int rebuild(List<AgentDtos.AgentArticle> articles) {
        if (!properties.isEnabled()) {
            return -1;
        }
        try {
            AgentDtos.IndexResult result = indexClient.post()
                    .uri("/v1/index/rebuild")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new AgentDtos.RebuildRequest(articles))
                    .retrieve()
                    .body(AgentDtos.IndexResult.class);
            return result == null || result.chunks() == null ? 0 : result.chunks();
        } catch (Exception e) {
            log.warn("ai-agent 全量重建索引失败：{}", e.getMessage());
            return -1;
        }
    }

    public Optional<AgentDtos.HealthResponse> healthInfo() {
        if (!properties.isEnabled()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(retrieveClient.get()
                    .uri("/health")
                    .retrieve()
                    .body(AgentDtos.HealthResponse.class));
        } catch (Exception e) {
            log.info("ai-agent 尚未就绪：{}", e.getMessage());
            return Optional.empty();
        }
    }

    public boolean healthy() {
        return healthInfo()
                .map(response -> "ok".equalsIgnoreCase(response.status()))
                .orElse(false);
    }
}
