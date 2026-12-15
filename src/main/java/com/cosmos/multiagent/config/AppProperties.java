// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @Valid @NotNull Aws aws,
        @Valid @NotNull DynamoDb dynamodb,
        @Valid @NotNull Vector vector,
        @Valid @NotNull Memory memory,
        @Valid @NotNull Search search,
        @Valid @NotNull Agents agents,
        Seed seed,
        Security security,
        RateLimit rateLimit,
        Chat chat,
        Safety safety) {

    public AppProperties {
        if (seed == null) seed = new Seed(50, 5000L);
        if (security == null) security = new Security("default", false);
        if (rateLimit == null) rateLimit = new RateLimit(20);
        if (chat == null) chat = new Chat(2000, 1024);
        if (safety == null) safety = new Safety(false);
    }

    public record Aws(
            @NotBlank String region,
            String dynamoDbEndpoint) {
        public Aws {
            if (region == null || region.isBlank()) region = "us-east-1";
        }
    }

    public record DynamoDb(
            @Valid @NotNull Tables tables) {
        public record Tables(
                @NotBlank String chatSession,
                @NotBlank String chatMemory,
                @NotBlank String chatTranscript,
                @NotBlank String pendingAction,
                @NotBlank String product,
                @NotBlank String user,
                @NotBlank String purchaseHistory) {
            public Tables {
                if (chatSession == null || chatSession.isBlank()) chatSession = "ChatSession";
                if (chatMemory == null || chatMemory.isBlank()) chatMemory = "ChatMemory";
                if (chatTranscript == null || chatTranscript.isBlank()) chatTranscript = "ChatTranscript";
                if (pendingAction == null || pendingAction.isBlank()) pendingAction = "PendingAction";
                if (product == null || product.isBlank()) product = "Product";
                if (user == null || user.isBlank()) user = "User";
                if (purchaseHistory == null || purchaseHistory.isBlank()) purchaseHistory = "PurchaseHistory";
            }
        }
    }

    public record Vector(
            @Min(1) int dimensions,
            @NotBlank String indexName) {
        public Vector {
            if (dimensions <= 0) dimensions = 1024;
            if (indexName == null || indexName.isBlank()) indexName = "products";
        }
    }

    public record Memory(@Min(1) int maxMessages) {
        public Memory {
            if (maxMessages <= 0) maxMessages = 20;
        }
    }

    public record Search(
            @Min(1) int topK,
            double similarityThreshold) {
        public Search {
            if (topK <= 0) topK = 3;
            if (similarityThreshold < 0.0) similarityThreshold = 0.0;
        }
    }

    public record Agents(@Min(1) int maxHandoffs) {
        public Agents {
            if (maxHandoffs <= 0) maxHandoffs = 2;
        }
    }

    public record Seed(
            @Min(1) int batchSize,
            @Min(0) long batchDelayMs) {
        public Seed {
            if (batchSize <= 0) batchSize = 50;
            if (batchDelayMs < 0) batchDelayMs = 5000L;
        }
    }

    public record Security(
            @NotBlank String defaultTenant,
            boolean anonymousDemo) {
        public Security {
            if (defaultTenant == null || defaultTenant.isBlank()) defaultTenant = "default";
        }
    }

    public record RateLimit(@Min(1) int requestsPerMinute) {
        public RateLimit {
            if (requestsPerMinute <= 0) requestsPerMinute = 20;
        }
    }

    public record Chat(
            @Min(1) int maxInputChars,
            @Min(1) int maxTokens) {
        public Chat {
            if (maxInputChars <= 0) maxInputChars = 2000;
            if (maxTokens <= 0) maxTokens = 1024;
        }
    }

    public record Safety(boolean promptShieldsEnabled) {
    }
}
