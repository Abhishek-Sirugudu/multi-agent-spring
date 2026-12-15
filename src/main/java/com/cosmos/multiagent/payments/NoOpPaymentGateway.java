// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.payments;

import com.cosmos.multiagent.repository.Order;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "app.payments.provider", havingValue = "none", matchIfMissing = true)
public class NoOpPaymentGateway implements PaymentGateway {

    @Override
    public CheckoutResult createCheckout(Order order, String idempotencyKey) {
        return new CheckoutResult(false, null, null);
    }

    @Override
    public String refund(Order order, String reason) {
        return null;
    }

    @Override
    public WebhookEvent verifyWebhook(String payload, String signatureHeader) {
        throw new IllegalArgumentException("Stripe webhooks are disabled when app.payments.provider=none");
    }

    @Override
    public boolean isEnabled() {
        return false;
    }
}
