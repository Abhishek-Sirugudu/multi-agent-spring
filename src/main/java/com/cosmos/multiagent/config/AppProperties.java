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
        @Valid @NotNull Agents agents) {

    public record Aws(
            @NotBlank String region,
            String dynamoDbEndpoint) {
        public Aws {
            if (region == null || region.isBlank()) {
                region = "us-east-1";
            }
        }
    }

    public record DynamoDb(
            @Valid @NotNull Tables tables) {
        public record Tables(
                @NotBlank String chatSession,
                @NotBlank String chatMemory,
                @NotBlank String product,
                @NotBlank String user,
                @NotBlank String purchaseHistory) {
            public Tables {
                if (chatSession == null || chatSession.isBlank()) chatSession = "ChatSession";
                if (chatMemory == null || chatMemory.isBlank()) chatMemory = "ChatMemory";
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

    public record Memory(
            @Min(1) int maxMessages) {
        public Memory {
            if (maxMessages <= 0) maxMessages = 20;
        }
    }

    public record Search(
            @Min(1) int topK) {
        public Search {
            if (topK <= 0) topK = 3;
        }
    }

    public record Agents(
            @Min(1) int maxHandoffs) {
        public Agents {
            if (maxHandoffs <= 0) maxHandoffs = 2;
        }
    }
}
