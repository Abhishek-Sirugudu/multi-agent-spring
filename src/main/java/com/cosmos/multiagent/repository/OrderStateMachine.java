// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.repository;

import java.util.Map;
import java.util.Set;

public final class OrderStateMachine {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS = Map.of(
            OrderStatus.PLACED, Set.of(OrderStatus.PAID, OrderStatus.FULFILLED, OrderStatus.REFUND_REQUESTED, OrderStatus.REFUNDED, OrderStatus.CANCELLED),
            OrderStatus.PAID, Set.of(OrderStatus.FULFILLED, OrderStatus.REFUND_REQUESTED, OrderStatus.REFUNDED, OrderStatus.CANCELLED),
            OrderStatus.FULFILLED, Set.of(OrderStatus.REFUND_REQUESTED, OrderStatus.REFUNDED),
            OrderStatus.REFUND_REQUESTED, Set.of(OrderStatus.REFUNDED),
            OrderStatus.REFUNDED, Set.of(),
            OrderStatus.CANCELLED, Set.of()
    );

    private OrderStateMachine() {
    }

    public static void transition(Order order, OrderStatus target) {
        OrderStatus current = order.getStatus();
        if (current == null || target == null) {
            throw new IllegalArgumentException("Order status and target must not be null");
        }
        Set<OrderStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(current, Set.of());
        if (!allowed.contains(target)) {
            throw new IllegalStateException(
                    "Illegal order status transition from " + current + " to " + target);
        }
        order.setStatus(target);
    }
}
