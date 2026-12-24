package com.example.aispringboot.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChatClientConfig {

    private static final Logger log = LoggerFactory.getLogger(ChatClientConfig.class);

    @Value("${spring.ai.openai.base-url:}")
    private String baseUrl;

    @Value("${spring.ai.openai.chat.options.model:}")
    private String model;

    @Value("${spring.ai.openai.api-key:}")
    private String apiKey;

    @Bean
    public ChatMemory chatMemory() {
        return MessageWindowChatMemory.builder()
                .maxMessages(30) // 保留最新30条消息
                .build();
    }

    @Bean("open-ai")
    public ChatClient openAiChatClient(OpenAiChatModel openAiChatModel) {
        return ChatClient.builder(openAiChatModel)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory()).build())
                .defaultSystem("你是一个专业的心理疏导师，温和耐心，善于倾听，能够提供专业的心理支持和建议").build();
    }

    /**
     * 启动时把「实际生效」的模型配置打出来，省得 key 没读到时只能靠 401 猜。
     * 只打 key 的长度，不打内容。
     */
    @PostConstruct
    void logAiConfig() {
        boolean configured = apiKey != null && !apiKey.isBlank() && !"sk-placeholder".equals(apiKey);
        log.info("AI 对话配置：base-url={} model={} api-key={}",
                baseUrl,
                model,
                configured ? "已配置（长度 " + apiKey.length() + "）" : "未配置，对话会 401，RAG/规则路径仍可用");
    }
}
