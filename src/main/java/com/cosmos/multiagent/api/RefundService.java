// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api;

import com.cosmos.multiagent.payments.PaymentGateway;
import com.cosmos.multiagent.repository.InventoryRepository;
import com.cosmos.multiagent.repository.Order;
import com.cosmos.multiagent.repository.OrderRepository;
import com.cosmos.multiagent.repository.OrderStateMachine;
import com.cosmos.multiagent.repository.OrderStatus;
import com.cosmos.multiagent.repository.PaymentStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
public class RefundService {

    private final OrderRepository orderRepository;
    private final InventoryRepository inventoryRepository;
    private final PaymentGateway paymentGateway;
    private final RefundPolicy refundPolicy;

    public RefundService(
            OrderRepository orderRepository,
            InventoryRepository inventoryRepository,
            PaymentGateway paymentGateway,
            RefundPolicy refundPolicy) {
        this.orderRepository = orderRepository;
        this.inventoryRepository = inventoryRepository;
        this.paymentGateway = paymentGateway;
        this.refundPolicy = refundPolicy;
    }

    public Order prepareCheck(String userId, String orderId, String reason) {
        Order order = orderRepository.findByUserIdAndOrderId(userId, orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + orderId));
        if (!userId.equals(order.getUserId())) {
            throw new SecurityException("Order does not belong to user");
        }
        refundPolicy.validate(order, reason, Instant.now());
        return order;
    }

    public Order confirmRefund(String userId, String orderId, String reason) {
        Order order = prepareCheck(userId, orderId, reason);
        OrderStateMachine.transition(order, OrderStatus.REFUND_REQUESTED);

        String gatewayRefundId = null;
        if (order.getPaymentStatus() == PaymentStatus.PAID) {
            gatewayRefundId = paymentGateway.refund(order, reason);
            order.setPaymentStatus(PaymentStatus.REFUNDED);
        }

        if (refundPolicy.isRestockOnRefund() && order.getLines() != null) {
            for (Order.OrderLine line : order.getLines()) {
                inventoryRepository.restock(line.getProductId(), line.getQuantity());
            }
        }

        OrderStateMachine.transition(order, OrderStatus.REFUNDED);
        order.setRefundId(gatewayRefundId != null ? gatewayRefundId : "refund-" + UUID.randomUUID());
        order.setRefundReason(reason != null && !reason.isBlank() ? reason.trim().toUpperCase() : "CHANGED_MIND");
        String now = Instant.now().toString();
        order.setRefundedAt(now);
        order.setUpdatedAt(now);
        return orderRepository.save(order);
    }
}
