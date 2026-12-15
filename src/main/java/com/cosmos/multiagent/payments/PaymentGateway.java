// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.payments;

import com.cosmos.multiagent.repository.Order;

public interface PaymentGateway {

    CheckoutResult createCheckout(Order order, String idempotencyKey);

    String refund(Order order, String reason);

    WebhookEvent verifyWebhook(String payload, String signatureHeader);

    boolean isEnabled();

    record CheckoutResult(boolean paymentRequired, String checkoutSessionId, String checkoutUrl) {
    }

    record WebhookEvent(String eventId, String eventType, String userId, String orderId, String paymentIntentId) {
    }
}
