package com.cosmos.multiagent.api;

import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.payments.NoOpPaymentGateway;
import com.cosmos.multiagent.repository.InventoryRepository;
import com.cosmos.multiagent.repository.Order;
import com.cosmos.multiagent.repository.OrderRepository;
import com.cosmos.multiagent.repository.OrderStatus;
import com.cosmos.multiagent.repository.Product;
import com.cosmos.multiagent.repository.ProductRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConversationEndToEndTest {

    @Test
    void productSearchOrderConfirmAndRefundFlowWithProductsSmallFixture() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        List<Map<String, Object>> fixture;
        try (InputStream is = new ClassPathResource("data/products-small.json").getInputStream()) {
            fixture = mapper.readValue(is, new TypeReference<>() {});
        }
        assertThat(fixture).isNotEmpty();

        Map<String, Object> first = fixture.get(0);
        String productId = String.valueOf(first.get("product_id"));
        String productName = String.valueOf(first.get("product_name"));
        String rawPrice = String.valueOf(first.get("price")).replaceAll("[^0-9.-]", "");
        BigDecimal price = new BigDecimal(rawPrice.isEmpty() ? "10.00" : rawPrice);

        Product product = new Product();
        product.setId(productId);
        product.setMetadata(new Product.Metadata(productId, price.toPlainString(), "USD", "General", productName));

        ProductRepository productRepo = mock(ProductRepository.class);
        when(productRepo.findFirstByMetadata_ProductId(productId)).thenReturn(List.of(product));

        InventoryRepository inventoryRepo = mock(InventoryRepository.class);
        Map<String, Order> orders = new ConcurrentHashMap<>();
        OrderRepository orderRepo = mock(OrderRepository.class);
        when(orderRepo.save(any())).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            orders.put(o.getOrderId(), o);
            return o;
        });
        when(orderRepo.findByUserIdAndOrderId(any(), any())).thenAnswer(inv ->
                Optional.ofNullable(orders.get(inv.getArgument(1))));
        when(orderRepo.findByConfirmationToken(any(), any())).thenReturn(Optional.empty());

        AppProperties props = new AppProperties(
                new AppProperties.Aws("us-east-1", ""),
                new AppProperties.DynamoDb(new AppProperties.DynamoDb.Tables(
                        "ChatSession", "ChatMemory", "ChatTranscript", "PendingAction",
                        "Product", "Customer", "Inventory", "Order", "NotificationOutbox")),
                new AppProperties.Vector(1024, "products"),
                new AppProperties.Memory(20),
                new AppProperties.Search(3, 0.0),
                new AppProperties.Agents(2),
                new AppProperties.Seed(50, 0, 25),
                new AppProperties.Security("default", false),
                new AppProperties.RateLimit(20),
                new AppProperties.Chat(2000, 1024),
                new AppProperties.Safety(false),
                new AppProperties.Catalog("USD"),
                new AppProperties.Refund(30, List.of("DEFECTIVE", "CHANGED_MIND"), true),
                new AppProperties.Payments("none", "", "", "http://localhost:8080/ok", "http://localhost:8080/cancel"),
                new AppProperties.Notifications("none", "", 3));

        OrderService orderService = new OrderService(orderRepo, productRepo, inventoryRepo, new NoOpPaymentGateway(), props);
        RefundService refundService = new RefundService(orderRepo, inventoryRepo, new NoOpPaymentGateway(), new RefundPolicy(props));

        OrderService.OrderConfirmation confirmation = orderService.confirmOrder("user-e2e", "default", productId, 1, "tok-e2e");
        assertThat(confirmation.order().getStatus()).isEqualTo(OrderStatus.PLACED);

        Order refunded = refundService.confirmRefund("user-e2e", confirmation.order().getOrderId(), "CHANGED_MIND");
        assertThat(refunded.getStatus()).isEqualTo(OrderStatus.REFUNDED);
        assertThat(refunded.getRefundId()).isNotBlank();
    }
}
