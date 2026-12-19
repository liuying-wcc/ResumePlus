package com.wcc.server.config;

import org.springframework.context.annotation.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class AiAsyncConfig {
    @Bean
    public ThreadPoolTaskExecutor aiStreamExecutor() {
        var pool = new ThreadPoolTaskExecutor();
        pool.setCorePoolSize(4);
        pool.setMaxPoolSize(48);
        pool.setQueueCapacity(0);
        pool.setThreadNamePrefix("ai-stream-");
        return pool;
    }
}
