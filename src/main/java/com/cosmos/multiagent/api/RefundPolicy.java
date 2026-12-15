// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api;

import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.repository.Order;
import com.cosmos.multiagent.repository.OrderStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

@Component
public class RefundPolicy {

    private static final Set<OrderStatus> REFUNDABLE_STATUSES = Set.of(
            OrderStatus.PLACED,
            OrderStatus.PAID,
            OrderStatus.FULFILLED);

    private final int windowDays;
    private final Set<String> allowedReasons;
    private final boolean restockOnRefund;

    public RefundPolicy(AppProperties props) {
        this.windowDays = props.refund().windowDays();
        this.allowedReasons = props.refund().allowedReasons().stream()
                .map(String::toUpperCase)
                .collect(java.util.stream.Collectors.toSet());
        this.restockOnRefund = props.refund().restockOnRefund();
    }

    public void validate(Order order, String reason, Instant now) {
        if (order.getRefundId() != null || order.getStatus() == OrderStatus.REFUNDED || order.getStatus() == OrderStatus.REFUND_REQUESTED) {
            throw new IllegalStateException("Order has already been refunded");
        }
        if (!REFUNDABLE_STATUSES.contains(order.getStatus())) {
            throw new IllegalStateException("Order status " + order.getStatus() + " is not eligible for refund");
        }
        Instant createdAt = Instant.parse(order.getCreatedAt());
        if (Duration.between(createdAt, now).toDays() > windowDays) {
            throw new IllegalStateException("Refund window of " + windowDays + " days has expired");
        }
        if (reason != null && !reason.isBlank() && !allowedReasons.contains(reason.trim().toUpperCase())) {
            throw new IllegalArgumentException("Invalid refund reason. Allowed: " + allowedReasons);
        }
    }

    public boolean isRestockOnRefund() {
        return restockOnRefund;
    }
}
