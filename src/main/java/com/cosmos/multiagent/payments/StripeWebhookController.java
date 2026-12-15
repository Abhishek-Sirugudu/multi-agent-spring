// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.payments;

import com.cosmos.multiagent.repository.Order;
import com.cosmos.multiagent.repository.OrderRepository;
import com.cosmos.multiagent.repository.OrderStateMachine;
import com.cosmos.multiagent.repository.OrderStatus;
import com.cosmos.multiagent.repository.PaymentStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.ArrayList;

@RestController
@RequestMapping("/api/payments/stripe")
public class StripeWebhookController {

    private final PaymentGateway paymentGateway;
    private final OrderRepository orderRepository;

    public StripeWebhookController(PaymentGateway paymentGateway, OrderRepository orderRepository) {
        this.paymentGateway = paymentGateway;
        this.orderRepository = orderRepository;
    }

    @PostMapping("/webhook")
    public ResponseEntity<String> handleWebhook(
            @RequestBody String payload,
            @RequestHeader(value = "Stripe-Signature", required = false) String signature) {
        PaymentGateway.WebhookEvent event = paymentGateway.verifyWebhook(payload, signature);
        if ("checkout.session.completed".equals(event.eventType())
                && event.userId() != null
                && event.orderId() != null) {
            orderRepository.findByUserIdAndOrderId(event.userId(), event.orderId())
                    .ifPresent(order -> markPaidIdempotent(order, event));
        }
        return ResponseEntity.ok("received");
    }

    private void markPaidIdempotent(Order order, PaymentGateway.WebhookEvent event) {
        if (order.getProcessedWebhookEvents() == null) {
            order.setProcessedWebhookEvents(new ArrayList<>());
        }
        if (order.getProcessedWebhookEvents().contains(event.eventId())) {
            return;
        }
        if (order.getStatus() == OrderStatus.PLACED) {
            OrderStateMachine.transition(order, OrderStatus.PAID);
        }
        order.setPaymentStatus(PaymentStatus.PAID);
        order.setPaymentIntentId(event.paymentIntentId());
        order.getProcessedWebhookEvents().add(event.eventId());
        order.setUpdatedAt(Instant.now().toString());
        orderRepository.save(order);
    }
}
