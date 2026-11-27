package com.rootcauseai.ai_analysis_service.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.backoff.ExponentialBackOffPolicy;
import org.springframework.retry.policy.SimpleRetryPolicy;
import org.springframework.retry.support.RetryTemplate;

@Configuration
public class AiAnalysisRetryConfig {

    @Bean
    public RetryTemplate aiAnalysisRetryTemplate() {

        SimpleRetryPolicy retryPolicy = new SimpleRetryPolicy(4);

        ExponentialBackOffPolicy backOffPolicy =
                new ExponentialBackOffPolicy();

        backOffPolicy.setInitialInterval(5000);
        backOffPolicy.setMultiplier(2.0);
        backOffPolicy.setMaxInterval(30000);

        return RetryTemplate.builder()
                .customPolicy(retryPolicy)
                .customBackoff(backOffPolicy)
                .build();
    }
}