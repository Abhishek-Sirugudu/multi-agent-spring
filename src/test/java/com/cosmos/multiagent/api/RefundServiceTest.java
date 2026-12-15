package com.cosmos.multiagent.api;

import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.payments.NoOpPaymentGateway;
import com.cosmos.multiagent.repository.InventoryRepository;
import com.cosmos.multiagent.repository.Order;
import com.cosmos.multiagent.repository.OrderRepository;
import com.cosmos.multiagent.repository.OrderStatus;
import com.cosmos.multiagent.repository.PaymentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    private RefundService refundService;

    @BeforeEach
    void setUp() {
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
        refundService = new RefundService(orderRepository, inventoryRepository, new NoOpPaymentGateway(), new RefundPolicy(props));
    }

    @Test
    void rejectsRefundAfterWindow() {
        Order order = new Order();
        order.setUserId("u1");
        order.setOrderId("ord-old");
        order.setStatus(OrderStatus.PAID);
        order.setCreatedAt(Instant.now().minus(45, ChronoUnit.DAYS).toString());

        when(orderRepository.findByUserIdAndOrderId("u1", "ord-old")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> refundService.confirmRefund("u1", "ord-old", "DEFECTIVE"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("window");
    }

    @Test
    void rejectsDoubleRefund() {
        Order order = new Order();
        order.setUserId("u1");
        order.setOrderId("ord-1");
        order.setStatus(OrderStatus.REFUNDED);
        order.setRefundId("ref-existing");
        order.setCreatedAt(Instant.now().toString());

        when(orderRepository.findByUserIdAndOrderId("u1", "ord-1")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> refundService.confirmRefund("u1", "ord-1", "DEFECTIVE"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already been refunded");
    }

    @Test
    void restocksAndTransitionsToRefunded() {
        Order order = new Order();
        order.setUserId("u1");
        order.setOrderId("ord-2");
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentStatus(PaymentStatus.NOT_COLLECTED);
        order.setLines(List.of(new Order.OrderLine("p1", "Widget", new java.math.BigDecimal("10.00"), 2)));
        order.setCreatedAt(Instant.now().toString());

        when(orderRepository.findByUserIdAndOrderId("u1", "ord-2")).thenReturn(Optional.of(order));
        when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Order refunded = refundService.confirmRefund("u1", "ord-2", "DEFECTIVE");

        assertThat(refunded.getStatus()).isEqualTo(OrderStatus.REFUNDED);
        assertThat(refunded.getRefundId()).isNotBlank();
        verify(inventoryRepository).restock("p1", 2);
    }
}
