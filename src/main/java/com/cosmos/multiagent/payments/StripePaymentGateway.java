// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.payments;

import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.repository.Order;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.Refund;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.net.Webhook;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import jakarta.annotation.PostConstruct;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
@ConditionalOnProperty(name = "app.payments.provider", havingValue = "stripe")
public class StripePaymentGateway implements PaymentGateway {

    private final AppProperties props;

    public StripePaymentGateway(AppProperties props) {
        this.props = props;
    }

    @PostConstruct
    void validateKeys() {
        String secretKey = props.payments().stripeSecretKey();
        String webhookSecret = props.payments().stripeWebhookSecret();
        if (secretKey == null || secretKey.isBlank()) {
            throw new IllegalStateException("app.payments.stripe-secret-key must be set when app.payments.provider=stripe");
        }
        if (webhookSecret == null || webhookSecret.isBlank()) {
            throw new IllegalStateException("app.payments.stripe-webhook-secret must be set when app.payments.provider=stripe");
        }
    }

    @Override
    public CheckoutResult createCheckout(Order order, String idempotencyKey) {
        try {
            List<SessionCreateParams.LineItem> lineItems = order.getLines().stream()
                    .map(line -> SessionCreateParams.LineItem.builder()
                            .setQuantity((long) line.getQuantity())
                            .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                    .setCurrency(order.getCurrency().toLowerCase())
                                    .setUnitAmount(line.getUnitPrice().multiply(BigDecimal.valueOf(100)).longValueExact())
                                    .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                            .setName(line.getName())
                                            .build())
                                    .build())
                            .build())
                    .toList();

            SessionCreateParams params = SessionCreateParams.builder()
                    .setMode(SessionCreateParams.Mode.PAYMENT)
                    .setSuccessUrl(props.payments().successUrl())
                    .setCancelUrl(props.payments().cancelUrl())
                    .addAllLineItem(lineItems)
                    .putMetadata("orderId", order.getOrderId())
                    .putMetadata("userId", order.getUserId())
                    .build();

            RequestOptions opts = RequestOptions.builder()
                    .setApiKey(props.payments().stripeSecretKey())
                    .setIdempotencyKey(idempotencyKey)
                    .build();

            Session session = Session.create(params, opts);
            return new CheckoutResult(true, session.getId(), session.getUrl());
        } catch (StripeException e) {
            throw new IllegalStateException("Stripe checkout creation failed: " + e.getCode(), e);
        }
    }

    @Override
    public String refund(Order order, String reason) {
        if (order.getPaymentIntentId() == null || order.getPaymentIntentId().isBlank()) {
            return null;
        }
        try {
            RefundCreateParams params = RefundCreateParams.builder()
                    .setPaymentIntent(order.getPaymentIntentId())
                    .putMetadata("orderId", order.getOrderId())
                    .putMetadata("reason", reason != null ? reason : "requested_by_customer")
                    .build();
            RequestOptions opts = RequestOptions.builder()
                    .setApiKey(props.payments().stripeSecretKey())
                    .setIdempotencyKey("refund-" + order.getOrderId())
                    .build();
            Refund refund = Refund.create(params, opts);
            return refund.getId();
        } catch (StripeException e) {
            throw new IllegalStateException("Stripe refund failed: " + e.getCode(), e);
        }
    }

    @Override
    public WebhookEvent verifyWebhook(String payload, String signatureHeader) {
        try {
            Event event = Webhook.constructEvent(payload, signatureHeader, props.payments().stripeWebhookSecret());
            String userId = null;
            String orderId = null;
            String paymentIntentId = null;
            if (event.getDataObjectDeserializer().getObject().isPresent()
                    && event.getDataObjectDeserializer().getObject().get() instanceof Session session) {
                userId = session.getMetadata() != null ? session.getMetadata().get("userId") : null;
                orderId = session.getMetadata() != null ? session.getMetadata().get("orderId") : null;
                paymentIntentId = session.getPaymentIntent();
            }
            return new WebhookEvent(event.getId(), event.getType(), userId, orderId, paymentIntentId);
        } catch (SignatureVerificationException e) {
            throw new IllegalArgumentException("Invalid Stripe webhook signature", e);
        }
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
