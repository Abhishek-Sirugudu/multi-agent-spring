// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api.tools;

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
public class RefundItem {

    private static final Logger logger = LoggerFactory.getLogger(RefundItem.class);
    private static final String ACTION_TYPE = "REFUND";

    private final PurchaseHistoryRepository purchaseHistoryRepository;
    private final PendingActionStore pendingActionStore;

    public RefundItem(
            PurchaseHistoryRepository purchaseHistoryRepository,
            PendingActionStore pendingActionStore) {
        this.purchaseHistoryRepository = purchaseHistoryRepository;
        this.pendingActionStore = pendingActionStore;
    }

    @Tool(description = "Prepare a refund for a purchased item and return a confirmation summary and token")
    public String prepareRefund(
            @ToolParam(description = "Product / item ID to refund") String itemId,
            ToolContext toolContext) {
        String userId = extractUserId(toolContext);
        if (userId == null) {
            return "ERR_NOT_ALLOWED";
        }
        String correlationId = UUID.randomUUID().toString();
        try {
            List<PurchaseHistory> results = purchaseHistoryRepository.findByUserIdAndItemId(userId, itemId);
            PurchaseHistory purchasedItem = results.stream()
                    .filter(p -> p.getDateOfRefund() == null)
                    .findFirst()
                    .orElse(null);
            if (purchasedItem == null) {
                return "ERR_NOT_FOUND: No refundable purchase of item ID " + itemId + " was found.";
            }
            String summary = String.format("Refund item %s (Order ID: %s, Amount: %s)",
                    itemId, purchasedItem.getId(), purchasedItem.getAmount());
            PendingAction pending = pendingActionStore.create(userId, ACTION_TYPE, itemId, summary);
            return String.format("Refund prepared: %s. Confirmation token: %s. Ask the user to confirm with 'yes' before calling confirmRefund.",
                    summary, pending.getToken());
        } catch (Exception e) {
            logger.error("ERR_INTERNAL [correlationId={}] preparing refund for itemId={}", correlationId, itemId, e);
            return "ERR_INTERNAL: Unable to prepare refund (ref: " + correlationId + ").";
        }
    }

    @Tool(description = "Confirm and process a previously prepared refund using its confirmation token")
    public String confirmRefund(
            @ToolParam(description = "Single-use confirmation token returned by prepareRefund") String token,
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
            List<PurchaseHistory> results = purchaseHistoryRepository.findByUserIdAndItemId(userId, pending.getItemId());
            PurchaseHistory purchasedItem = results.stream()
                    .filter(p -> p.getDateOfRefund() == null)
                    .findFirst()
                    .orElse(null);

            if (purchasedItem == null) {
                return "ERR_NOT_FOUND: No refundable purchase of item ID " + pending.getItemId() + " was found.";
            }

            String dateOfRefund = DateTimeFormatter.ISO_OFFSET_DATE_TIME
                    .withZone(ZoneOffset.UTC)
                    .format(Instant.now());
            purchasedItem.setDateOfRefund(dateOfRefund);
            purchaseHistoryRepository.save(purchasedItem);
            return String.format("Refund processed for item %s. Order ID: %s.",
                    purchasedItem.getItemId(), purchasedItem.getId());
        } catch (Exception e) {
            logger.error("ERR_INTERNAL [correlationId={}] confirming refund", correlationId, e);
            return "ERR_INTERNAL: Unable to confirm refund (ref: " + correlationId + ").";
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
