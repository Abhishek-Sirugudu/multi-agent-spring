// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api.tools;

import com.cosmos.multiagent.api.RefundService;
import com.cosmos.multiagent.repository.Order;
import com.cosmos.multiagent.security.PendingAction;
import com.cosmos.multiagent.security.PendingActionStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class RefundItem {

    private static final Logger logger = LoggerFactory.getLogger(RefundItem.class);
    private static final String ACTION_TYPE = "REFUND";

    private final RefundService refundService;
    private final PendingActionStore pendingActionStore;

    public RefundItem(RefundService refundService, PendingActionStore pendingActionStore) {
        this.refundService = refundService;
        this.pendingActionStore = pendingActionStore;
    }

    @Tool(description = "Prepare a refund for an order and return a confirmation summary and token")
    public String prepareRefund(
            @ToolParam(description = "Order ID to refund") String orderId,
            @ToolParam(description = "Refund reason (DEFECTIVE, WRONG_ITEM, NOT_AS_DESCRIBED, CHANGED_MIND)", required = false) String reason,
            ToolContext toolContext) {
        String userId = extractUserId(toolContext);
        if (userId == null) {
            return "ERR_NOT_ALLOWED";
        }
        String correlationId = UUID.randomUUID().toString();
        try {
            Order order = refundService.prepareCheck(userId, orderId, reason);
            String summary = String.format("Refund order %s (Total: %s %s)",
                    order.getOrderId(), order.getTotal(), order.getCurrency());
            PendingAction pending = pendingActionStore.create(userId, ACTION_TYPE, orderId, summary);
            pending.setReason(reason);
            return String.format("Refund prepared: %s. Confirmation token: %s. Ask the user to confirm with 'yes' before calling confirmRefund.",
                    summary, pending.getToken());
        } catch (SecurityException e) {
            return "ERR_NOT_ALLOWED";
        } catch (IllegalArgumentException | IllegalStateException e) {
            return "ERR_NOT_ELIGIBLE: " + e.getMessage();
        } catch (Exception e) {
            logger.error("ERR_INTERNAL [correlationId={}] preparing refund for orderId={}", correlationId, orderId, e);
            return "ERR_INTERNAL: Unable to prepare refund (ref: " + correlationId + ").";
        }
    }

    @Tool(description = "Confirm and process a previously prepared refund using its confirmation token")
    public String confirmRefund(
            @ToolParam(description = "Single-use confirmation token returned by prepareRefund") String token,
            @ToolParam(description = "Optional refund reason", required = false) String reason,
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
            String effectiveReason = (reason != null && !reason.isBlank()) ? reason : pending.getReason();
            Order refunded = refundService.confirmRefund(userId, pending.getItemId(), effectiveReason);
            return String.format("Refund processed for order %s. Refund ID: %s.",
                    refunded.getOrderId(), refunded.getRefundId());
        } catch (SecurityException e) {
            return "ERR_NOT_ALLOWED";
        } catch (IllegalArgumentException | IllegalStateException e) {
            return "ERR_NOT_ELIGIBLE: " + e.getMessage();
        } catch (Exception e) {
            logger.error("ERR_INTERNAL [correlationId={}] confirming refund", correlationId, e);
            return "ERR_INTERNAL: Unable to confirm refund (ref: " + correlationId + ").";
        }
    }

    private static String extractUserId(ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) return null;
        Object val = toolContext.getContext().get("userId");
        return val != null ? String.valueOf(val) : null;
    }
}
