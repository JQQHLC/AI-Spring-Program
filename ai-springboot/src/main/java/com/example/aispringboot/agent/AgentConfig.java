package com.example.aispringboot.agent;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * 智能层相关 Bean：索引同步用独立线程池，避免拖慢文章保存接口。
 */
@Configuration
@EnableAsync
@EnableConfigurationProperties(AgentProperties.class)
public class AgentConfig {

    @Bean("agentSyncExecutor")
    public Executor agentSyncExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("agent-sync-");
        executor.initialize();
        return executor;
    }
}
