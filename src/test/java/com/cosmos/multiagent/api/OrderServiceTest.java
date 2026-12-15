package com.cosmos.multiagent.api;

import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.payments.NoOpPaymentGateway;
import com.cosmos.multiagent.repository.InventoryRepository;
import com.cosmos.multiagent.repository.OrderRepository;
import com.cosmos.multiagent.repository.OutOfStockException;
import com.cosmos.multiagent.repository.PaymentStatus;
import com.cosmos.multiagent.repository.Product;
import com.cosmos.multiagent.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    @Test
    void concurrentOrdersForLastUnitAllowExactlyOneSuccess() throws Exception {
        Product product = new Product();
        product.setId("p1");
        product.setMetadata(new Product.Metadata("p1", "10.00", "USD", "Gear", "Widget"));
        when(productRepository.findFirstByMetadata_ProductId("p1")).thenReturn(List.of(product));
        when(orderRepository.findByConfirmationToken(anyString(), anyString())).thenReturn(Optional.empty());
        when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AtomicInteger stock = new AtomicInteger(1);
        doAnswer(inv -> {
            if (stock.getAndDecrement() <= 0) {
                throw new OutOfStockException("p1", 1);
            }
            return null;
        }).when(inventoryRepository).decrementStock("p1", 1);

        OrderService service = new OrderService(
                orderRepository, productRepository, inventoryRepository, new NoOpPaymentGateway(), defaultProps());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        Callable<Boolean> task1 = () -> tryOrder(service, "u1", "tok-1");
        Callable<Boolean> task2 = () -> tryOrder(service, "u2", "tok-2");

        List<Future<Boolean>> results = pool.invokeAll(List.of(task1, task2));
        pool.shutdown();

        long successes = results.stream().filter(f -> {
            try { return f.get(); } catch (Exception e) { return false; }
        }).count();
        assertThat(successes).isEqualTo(1);
    }

    @Test
    void noOpPaymentGatewayMarksOrderAsNotCollected() {
        Product product = new Product();
        product.setId("p1");
        product.setMetadata(new Product.Metadata("p1", "15.00", "USD", "Gear", "Widget"));
        when(productRepository.findFirstByMetadata_ProductId("p1")).thenReturn(List.of(product));
        when(orderRepository.findByConfirmationToken("u1", "tok-1")).thenReturn(Optional.empty());
        when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        OrderService service = new OrderService(
                orderRepository, productRepository, inventoryRepository, new NoOpPaymentGateway(), defaultProps());

        OrderService.OrderConfirmation confirmation = service.confirmOrder("u1", "default", "p1", 2, "tok-1");

        assertThat(confirmation.paymentRequired()).isFalse();
        assertThat(confirmation.order().getPaymentStatus()).isEqualTo(PaymentStatus.NOT_COLLECTED);
        assertThat(confirmation.order().getTotal()).isEqualByComparingTo("30.00");
    }

    private static boolean tryOrder(OrderService service, String userId, String token) {
        try {
            service.confirmOrder(userId, "default", "p1", 1, token);
            return true;
        } catch (OutOfStockException e) {
            return false;
        }
    }

    private static AppProperties defaultProps() {
        return new AppProperties(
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
                new AppProperties.Refund(30, List.of("DEFECTIVE"), true),
                new AppProperties.Payments("none", "", "", "http://localhost:8080/ok", "http://localhost:8080/cancel"),
                new AppProperties.Notifications("none", "", 3));
    }
}
