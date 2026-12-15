// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api;

import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.payments.PaymentGateway;
import com.cosmos.multiagent.repository.InventoryRepository;
import com.cosmos.multiagent.repository.Order;
import com.cosmos.multiagent.repository.OrderRepository;
import com.cosmos.multiagent.repository.OrderStatus;
import com.cosmos.multiagent.repository.PaymentStatus;
import com.cosmos.multiagent.repository.Product;
import com.cosmos.multiagent.repository.ProductRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final PaymentGateway paymentGateway;
    private final AppProperties props;

    public OrderService(
            OrderRepository orderRepository,
            ProductRepository productRepository,
            InventoryRepository inventoryRepository,
            PaymentGateway paymentGateway,
            AppProperties props) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.paymentGateway = paymentGateway;
        this.props = props;
    }

    public OrderConfirmation confirmOrder(
            String userId,
            String tenantId,
            String productId,
            int quantity,
            String confirmationToken) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be at least 1");
        }
        Optional<Order> existing = orderRepository.findByConfirmationToken(userId, confirmationToken);
        if (existing.isPresent()) {
            Order o = existing.get();
            return new OrderConfirmation(o, false, null);
        }

        Product product = productRepository.findFirstByMetadata_ProductId(productId).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Product not found: " + productId));

        inventoryRepository.decrementStock(productId, quantity);

        BigDecimal unitPrice = new BigDecimal(product.getMetadata().getPrice());
        BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(quantity));
        String currency = product.getMetadata().getCurrency() != null
                ? product.getMetadata().getCurrency()
                : props.catalog().currency();
        String now = Instant.now().toString();

        Order order = new Order();
        order.setUserId(userId);
        order.setOrderId(UUID.randomUUID().toString());
        order.setTenantId(tenantId);
        order.setLines(List.of(new Order.OrderLine(
                productId,
                product.getMetadata().getProductName(),
                unitPrice,
                quantity)));
        order.setTotal(total);
        order.setCurrency(currency);
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentStatus(paymentGateway.isEnabled() ? PaymentStatus.PENDING : PaymentStatus.NOT_COLLECTED);
        order.setConfirmationToken(confirmationToken);
        order.setCreatedAt(now);
        order.setUpdatedAt(now);

        PaymentGateway.CheckoutResult checkout = paymentGateway.createCheckout(order, confirmationToken);
        if (checkout.paymentRequired()) {
            order.setCheckoutSessionId(checkout.checkoutSessionId());
        }
        orderRepository.save(order);
        return new OrderConfirmation(order, checkout.paymentRequired(), checkout.checkoutUrl());
    }

    public record OrderConfirmation(Order order, boolean paymentRequired, String checkoutUrl) {
    }
}
