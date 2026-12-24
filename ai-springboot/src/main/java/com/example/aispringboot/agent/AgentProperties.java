package com.example.aispringboot.agent;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Python 智能层（ai-agent）连接配置。
 * 关闭 enabled 或 Python 不可用时，主链路会自动降级为无 RAG 的 Spring AI 回答。
 */
@Data
@ConfigurationProperties(prefix = "app.agent")
public class AgentProperties {

    /** 是否启用 Python 智能层 */
    private boolean enabled = true;

    /** ai-agent 服务地址 */
    private String baseUrl = "http://127.0.0.1:8000";

    /** 内部服务令牌，必须与 ai-agent 的 SERVICE_TOKEN 一致（由环境变量 AGENT_TOKEN 提供） */
    private String token;

    /** 检索超时（毫秒），超时即降级 */
    private int timeoutMs = 900;

    /** 建索引超时（毫秒），embedding 调用较慢 */
    private int indexTimeoutMs = 30000;

    /** 周报工作流超时（毫秒），LLM 生成较慢 */
    private int workflowTimeoutMs = 60000;

    /** 连接超时（毫秒） */
    private int connectTimeoutMs = 300;

    /** 每次注入 Prompt 的资料条数 */
    private int topK = 4;

    /** 注入 Prompt 的最大字符数，防止上下文过长 */
    private int maxContextChars = 2400;
}
