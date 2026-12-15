// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api;

import com.cosmos.multiagent.agent.memory.DynamoDbChatMemoryRepository;
import com.cosmos.multiagent.config.AppProperties;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClientBuilder;

import java.net.URI;

@Configuration
public class MultiAgentConfig {

    private static final Logger logger = LoggerFactory.getLogger(MultiAgentConfig.class);

    @Bean
    public DynamoDbClient dynamoDbClient(AppProperties props) {
        DynamoDbClientBuilder builder = DynamoDbClient.builder()
                .region(Region.of(props.aws().region()))
                .credentialsProvider(DefaultCredentialsProvider.create());
        String endpoint = props.aws().dynamoDbEndpoint();
        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    @Bean
    public DynamoDbEnhancedClient dynamoDbEnhancedClient(DynamoDbClient dynamoDbClient) {
        return DynamoDbEnhancedClient.builder()
                .dynamoDbClient(dynamoDbClient)
                .build();
    }

    @Bean
    public ObservationRegistry observationRegistry() {
        return ObservationRegistry.create();
    }

    @Bean
    public ChatMemoryRepository chatMemoryRepository(
            DynamoDbEnhancedClient enhancedClient,
            AppProperties props) {
        return new DynamoDbChatMemoryRepository(enhancedClient, props);
    }

    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository chatMemoryRepository, AppProperties props) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .maxMessages(props.memory().maxMessages())
                .build();
    }

    @Bean
    public ApplicationRunner checkEmbeddingDimensions(EmbeddingModel embeddingModel, AppProperties props) {
        return args -> {
            try {
                int actual = embeddingModel.dimensions();
                int expected = props.vector().dimensions();
                if (actual != expected) {
                    throw new IllegalStateException("Embedding model returns " + actual
                            + " dimensions but vector store is configured for " + expected);
                }
            } catch (IllegalStateException e) {
                throw e;
            } catch (Exception e) {
                logger.warn("Skipping startup embedding dimension check: {}", e.getMessage());
            }
        };
    }
}
