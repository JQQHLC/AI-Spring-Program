package com.example.aispringboot.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

/**
 * 启动时把已发布文章同步给 Python（异步执行，不阻塞 Spring Boot 启动）。
 * 如果 Python 还没起，这里会跳过，之后可在后台点「重建索引」补齐。
 */
@Component
public class AgentBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AgentBootstrap.class);

    private final AgentProperties properties;
    private final AiAgentClient client;
    private final KnowledgeIndexSyncService indexSync;

    public AgentBootstrap(AgentProperties properties,
                          AiAgentClient client,
                          KnowledgeIndexSyncService indexSync) {
        this.properties = properties;
        this.client = client;
        this.indexSync = indexSync;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isEnabled()) {
            log.info("ai-agent 已关闭（app.agent.enabled=false），跳过启动同步");
            return;
        }
        CompletableFuture.runAsync(() -> {
            if (!client.healthy()) {
                log.warn("ai-agent 未就绪，跳过启动同步；启动 ai-agent 后可在后台点「重建索引」");
                return;
            }
            try {
                int chunks = indexSync.rebuildNow();
                log.info("ai-agent 启动同步完成，写入 {} 个知识块", chunks);
            } catch (Exception e) {
                log.warn("ai-agent 启动同步失败：{}", e.getMessage());
            }
        });
    }
}
