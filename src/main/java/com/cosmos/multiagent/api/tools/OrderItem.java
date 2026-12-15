// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api.tools;

import com.cosmos.multiagent.api.OrderService;
import com.cosmos.multiagent.repository.OutOfStockException;
import com.cosmos.multiagent.repository.Product;
import com.cosmos.multiagent.repository.ProductRepository;
import com.cosmos.multiagent.security.PendingAction;
import com.cosmos.multiagent.security.PendingActionStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class OrderItem {

    private static final Logger logger = LoggerFactory.getLogger(OrderItem.class);
    private static final String ACTION_TYPE = "ORDER";

    private final OrderService orderService;
    private final ProductRepository productsRepository;
    private final PendingActionStore pendingActionStore;

    public OrderItem(
            OrderService orderService,
            ProductRepository productsRepository,
            PendingActionStore pendingActionStore) {
        this.orderService = orderService;
        this.productsRepository = productsRepository;
        this.pendingActionStore = pendingActionStore;
    }

    @Tool(description = "Prepare an order for a product and quantity, returning a confirmation summary and token")
    public String prepareOrder(
            @ToolParam(description = "Product / item ID to order") String itemId,
            @ToolParam(description = "Quantity to order (default 1)", required = false) Integer quantity,
            ToolContext toolContext) {
        String userId = extractUserId(toolContext);
        if (userId == null) {
            return "ERR_NOT_ALLOWED";
        }
        int qty = (quantity == null || quantity <= 0) ? 1 : quantity;
        String correlationId = UUID.randomUUID().toString();
        try {
            List<Product> results = productsRepository.findFirstByMetadata_ProductId(itemId);
            Optional<Product> productOpt = results.isEmpty() ? Optional.empty() : Optional.of(results.get(0));
            if (productOpt.isEmpty()) {
                return "ERR_NOT_FOUND: Product " + itemId + " was not found.";
            }
            Product product = productOpt.get();
            BigDecimal total = new BigDecimal(product.getMetadata().getPrice()).multiply(BigDecimal.valueOf(qty));
            String currency = product.getMetadata().getCurrency() != null ? product.getMetadata().getCurrency() : "USD";
            String summary = String.format("%dx %s (%s) — Total: %s %s",
                    qty, product.getMetadata().getProductName(), itemId, total, currency);

            PendingAction pending = pendingActionStore.create(userId, ACTION_TYPE, itemId, summary);
            pending.setQuantity(qty);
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
            @ToolParam(description = "Quantity to order (must match prepared quantity, default 1)", required = false) Integer quantity,
            ToolContext toolContext) {
        String userId = extractUserId(toolContext);
        String tenantId = extractTenantId(toolContext);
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
            int qty = (quantity != null && quantity > 0) ? quantity : (pending.getQuantity() > 0 ? pending.getQuantity() : 1);

            OrderService.OrderConfirmation confirmation = orderService.confirmOrder(
                    userId, tenantId, pending.getItemId(), qty, token);

            if (confirmation.paymentRequired()) {
                return String.format("Order %s placed (total %s %s). Payment required — checkout URL: %s",
                        confirmation.order().getOrderId(),
                        confirmation.order().getTotal(),
                        confirmation.order().getCurrency(),
                        confirmation.checkoutUrl());
            }
            return String.format("Order %s placed (total %s %s). Payment status: NOT_COLLECTED (no payment was taken because payment provider is disabled).",
                    confirmation.order().getOrderId(),
                    confirmation.order().getTotal(),
                    confirmation.order().getCurrency());
        } catch (OutOfStockException e) {
            return "ERR_OUT_OF_STOCK: " + e.getMessage();
        } catch (Exception e) {
            logger.error("ERR_INTERNAL [correlationId={}] confirming order", correlationId, e);
            return "ERR_INTERNAL: Unable to confirm order (ref: " + correlationId + ").";
        }
    }

    private static String extractUserId(ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) return null;
        Object val = toolContext.getContext().get("userId");
        return val != null ? String.valueOf(val) : null;
    }

    private static String extractTenantId(ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) return "default";
        Object val = toolContext.getContext().get("tenantId");
        return val != null ? String.valueOf(val) : "default";
    }
}
