// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent;

import com.cosmos.multiagent.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.cosmos.multiagent")
@EnableConfigurationProperties(AppProperties.class)
@EnableScheduling
public class MultiAgentApplication {

    private static final Logger logger = LoggerFactory.getLogger(MultiAgentApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(MultiAgentApplication.class, args);
    }

    @Bean
    ApplicationRunner logEffectiveConfiguration(Environment env, AppProperties props) {
        return args -> {
            String chatModel = env.getProperty("spring.ai.bedrock.converse.chat.model", "<default>");
            String temperature = env.getProperty("spring.ai.bedrock.converse.chat.temperature", "<default>");
            String embeddingModel = env.getProperty("spring.ai.bedrock.titan.embedding.model", "<default>");
            logger.info(
                    "Effective AI & AWS config -> chatModel={}, temperature={}, embeddingModel={}, awsRegion={}, vectorDimensions={}, memoryMaxMessages={}, searchTopK={}, maxHandoffs={}",
                    chatModel,
                    temperature,
                    embeddingModel,
                    props.aws().region(),
                    props.vector().dimensions(),
                    props.memory().maxMessages(),
                    props.search().topK(),
                    props.agents().maxHandoffs());
        };
    }
}
