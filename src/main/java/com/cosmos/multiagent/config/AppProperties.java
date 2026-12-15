// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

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
        Safety safety,
        Catalog catalog,
        Refund refund,
        Payments payments,
        Notifications notifications) {

    public AppProperties {
        if (seed == null) seed = new Seed(50, 5000L, 25);
        if (security == null) security = new Security("default", false);
        if (rateLimit == null) rateLimit = new RateLimit(20);
        if (chat == null) chat = new Chat(2000, 1024);
        if (safety == null) safety = new Safety(false);
        if (catalog == null) catalog = new Catalog("USD");
        if (refund == null) refund = new Refund(30, List.of("DEFECTIVE", "WRONG_ITEM", "NOT_AS_DESCRIBED", "CHANGED_MIND"), true);
        if (payments == null) payments = new Payments("none", "", "", "http://localhost:8080/payment/success", "http://localhost:8080/payment/cancel");
        if (notifications == null) notifications = new Notifications("none", "", 3);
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
                @NotBlank String customer,
                @NotBlank String inventory,
                @NotBlank String order,
                @NotBlank String notificationOutbox) {
            public Tables {
                if (chatSession == null || chatSession.isBlank()) chatSession = "ChatSession";
                if (chatMemory == null || chatMemory.isBlank()) chatMemory = "ChatMemory";
                if (chatTranscript == null || chatTranscript.isBlank()) chatTranscript = "ChatTranscript";
                if (pendingAction == null || pendingAction.isBlank()) pendingAction = "PendingAction";
                if (product == null || product.isBlank()) product = "Product";
                if (customer == null || customer.isBlank()) customer = "Customer";
                if (inventory == null || inventory.isBlank()) inventory = "Inventory";
                if (order == null || order.isBlank()) order = "Order";
                if (notificationOutbox == null || notificationOutbox.isBlank()) notificationOutbox = "NotificationOutbox";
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
            @Min(0) long batchDelayMs,
            @Min(0) int initialStock) {
        public Seed {
            if (batchSize <= 0) batchSize = 50;
            if (batchDelayMs < 0) batchDelayMs = 5000L;
            if (initialStock <= 0) initialStock = 25;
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

    public record Catalog(@NotBlank String currency) {
        public Catalog {
            if (currency == null || currency.isBlank()) currency = "USD";
        }
    }

    public record Refund(
            @Min(1) int windowDays,
            List<String> allowedReasons,
            boolean restockOnRefund) {
        public Refund {
            if (windowDays <= 0) windowDays = 30;
            if (allowedReasons == null || allowedReasons.isEmpty()) {
                allowedReasons = List.of("DEFECTIVE", "WRONG_ITEM", "NOT_AS_DESCRIBED", "CHANGED_MIND");
            }
        }
    }

    public record Payments(
            @NotBlank String provider,
            String stripeSecretKey,
            String stripeWebhookSecret,
            String successUrl,
            String cancelUrl) {
        public Payments {
            if (provider == null || provider.isBlank()) provider = "none";
            if (successUrl == null || successUrl.isBlank()) successUrl = "http://localhost:8080/payment/success";
            if (cancelUrl == null || cancelUrl.isBlank()) cancelUrl = "http://localhost:8080/payment/cancel";
        }
    }

    public record Notifications(
            @NotBlank String provider,
            String sesFromAddress,
            @Min(1) int maxAttempts) {
        public Notifications {
            if (provider == null || provider.isBlank()) provider = "none";
            if (maxAttempts <= 0) maxAttempts = 3;
        }
    }
}
