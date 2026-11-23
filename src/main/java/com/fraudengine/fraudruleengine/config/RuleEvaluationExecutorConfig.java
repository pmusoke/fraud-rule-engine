package com.fraudengine.fraudruleengine.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
public class RuleEvaluationExecutorConfig {

    @Bean("ruleEvaluationExecutor")
    public Executor ruleEvaluationExecutor() {

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        // creation of 4 worker threads
        executor.setCorePoolSize(4);

        // set maximum of 4 worker threads
        executor.setMaxPoolSize(4);

        // allows up to 100 tasks to wait for a worker
        executor.setQueueCapacity(100);

        // makes worker threads easier to identify in logs
        executor.setThreadNamePrefix("rule-evaluator-");

        executor.initialize();

        return executor;
    }
}
