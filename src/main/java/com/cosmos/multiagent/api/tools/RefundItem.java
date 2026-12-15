// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api.tools;

import com.cosmos.multiagent.repository.PurchaseHistory;
import com.cosmos.multiagent.repository.PurchaseHistoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
public class RefundItem {

    private final PurchaseHistoryRepository purchaseHistoryRepository;

    private static final Logger logger = LoggerFactory.getLogger(RefundItem.class);

    public RefundItem(PurchaseHistoryRepository purchaseHistoryRepository) {
        this.purchaseHistoryRepository = purchaseHistoryRepository;
    }

    @Tool(description = "Refund an item")
    public String refundItem(
            @ToolParam(description = "Customer user ID") String userId,
            @ToolParam(description = "Product / item ID to refund") String itemId) {
        logger.info("Called refundItem() tool for userId={}, itemId={}", userId, itemId);
        try {
            List<PurchaseHistory> results = purchaseHistoryRepository.findByUserIdAndItemId(userId, itemId);
            PurchaseHistory purchasedItem = results.stream()
                    .filter(p -> p.getDateOfRefund() == null)
                    .findFirst()
                    .orElse(null);

            if (purchasedItem == null) {
                return String.format("No refundable purchase of item ID %s was found for user ID %s.", itemId, userId);
            }

            String dateOfRefund = DateTimeFormatter.ISO_OFFSET_DATE_TIME
                    .withZone(ZoneOffset.UTC)
                    .format(Instant.now());
            purchasedItem.setDateOfRefund(dateOfRefund);
            purchaseHistoryRepository.save(purchasedItem);
            return String.format(
                    "Refund processed for product %s for user ID %s. Order ID: %s.",
                    purchasedItem.getItemId(), userId, purchasedItem.getId());
        } catch (Exception e) {
            logger.error("Error processing refund for userId={}, itemId={}", userId, itemId, e);
            return "An error occurred while processing the refund.";
        }
    }
}
