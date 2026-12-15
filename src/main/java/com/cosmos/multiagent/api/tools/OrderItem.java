// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api.tools;

import com.cosmos.multiagent.repository.Product;
import com.cosmos.multiagent.repository.ProductRepository;
import com.cosmos.multiagent.repository.PurchaseHistory;
import com.cosmos.multiagent.repository.PurchaseHistoryRepository;
import com.cosmos.multiagent.security.PendingAction;
import com.cosmos.multiagent.security.PendingActionStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class OrderItem {

    private static final Logger logger = LoggerFactory.getLogger(OrderItem.class);
    private static final String ACTION_TYPE = "ORDER";

    private final PurchaseHistoryRepository purchaseHistoryRepository;
    private final ProductRepository productsRepository;
    private final PendingActionStore pendingActionStore;

    public OrderItem(
            PurchaseHistoryRepository purchaseHistoryRepository,
            ProductRepository productsRepository,
            PendingActionStore pendingActionStore) {
        this.purchaseHistoryRepository = purchaseHistoryRepository;
        this.productsRepository = productsRepository;
        this.pendingActionStore = pendingActionStore;
    }

    @Tool(description = "Prepare an order for a product and return a confirmation summary and token")
    public String prepareOrder(
            @ToolParam(description = "Product / item ID to order") String itemId,
            ToolContext toolContext) {
        String userId = extractUserId(toolContext);
        if (userId == null) {
            return "ERR_NOT_ALLOWED";
        }
        String correlationId = UUID.randomUUID().toString();
        try {
            List<Product> results = productsRepository.findFirstByMetadata_ProductId(itemId);
            Optional<Product> productOpt = results.isEmpty() ? Optional.empty() : Optional.of(results.get(0));
            if (productOpt.isEmpty()) {
                return "ERR_NOT_FOUND: Product " + itemId + " was not found.";
            }
            Product product = productOpt.get();
            String summary = String.format("Order %s (%s) for %s",
                    product.getMetadata().getProductName(),
                    itemId,
                    product.getMetadata().getPrice());
            PendingAction pending = pendingActionStore.create(userId, ACTION_TYPE, itemId, summary);
            return String.format("Order prepared: %s. Confirmation token: %s. Ask the user to confirm with 'yes' before calling confirmOrder.",
                    summary, pending.getToken());
        } catch (Exception e) {
            logger.error("ERR_INTERNAL [correlationId={}] preparing order for itemId={}", correlationId, itemId, e);
            return "ERR_INTERNAL: Unable to prepare order (ref: " + correlationId + ").";
        }
    }

    @Tool(description = "Confirm and place a previously prepared order using its confirmation token")
    public String confirmOrder(
            @ToolParam(description = "Single-use confirmation token returned by prepareOrder") String token,
            ToolContext toolContext) {
        String userId = extractUserId(toolContext);
        if (userId == null) {
            return "ERR_NOT_ALLOWED";
        }
        String correlationId = UUID.randomUUID().toString();
        try {
            Optional<PendingAction> pendingOpt = pendingActionStore.consume(userId, token, ACTION_TYPE);
            if (pendingOpt.isEmpty()) {
                return "ERR_INVALID_TOKEN: Confirmation token is missing, expired, or invalid.";
            }
            PendingAction pending = pendingOpt.get();
            List<Product> results = productsRepository.findFirstByMetadata_ProductId(pending.getItemId());
            if (results.isEmpty()) {
                return "ERR_NOT_FOUND: Product " + pending.getItemId() + " was not found.";
            }
            Product product = results.get(0);
            String dateOfPurchase = DateTimeFormatter.ISO_OFFSET_DATE_TIME
                    .withZone(ZoneOffset.UTC)
                    .format(Instant.now());

            PurchaseHistory purchase = new PurchaseHistory();
            purchase.setId(UUID.randomUUID().toString());
            purchase.setUserId(userId);
            purchase.setAmount(product.getMetadata().getPrice());
            purchase.setDateOfPurchase(dateOfPurchase);
            purchase.setItemId(pending.getItemId());
            purchaseHistoryRepository.save(purchase);

            return String.format("Order placed. Order ID: %s, Item ID: %s.", purchase.getId(), pending.getItemId());
        } catch (Exception e) {
            logger.error("ERR_INTERNAL [correlationId={}] confirming order", correlationId, e);
            return "ERR_INTERNAL: Unable to confirm order (ref: " + correlationId + ").";
        }
    }

    private static String extractUserId(ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) {
            return null;
        }
        Object val = toolContext.getContext().get("userId");
        return val != null ? String.valueOf(val) : null;
    }
}
