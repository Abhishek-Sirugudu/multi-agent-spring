package com.cosmos.multiagent.notifications;

import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.repository.Customer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NotificationOutboxWorkerTest {

    @Test
    void retriesWithBackoffThenMarksFailedAfterMaxAttempts() {
        NotificationOutboxRepository repo = mock(NotificationOutboxRepository.class);
        NotificationService service = mock(NotificationService.class);
        when(service.isEnabled()).thenReturn(true);
        doThrow(new RuntimeException("SES down")).when(service).deliver(anyString(), anyString(), anyString(), anyString());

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
                new AppProperties.Refund(30, List.of("DEFECTIVE"), true),
                new AppProperties.Payments("none", "", "", "http://localhost:8080/ok", "http://localhost:8080/cancel"),
                new AppProperties.Notifications("aws", "no-reply@example.com", 3));

        NotificationOutboxWorker worker = new NotificationOutboxWorker(repo, service, props);

        NotificationOutbox item = new NotificationOutbox();
        item.setOutboxId("out-1");
        item.setUserId("u1");
        item.setChannel("email");
        item.setRecipient("u1@example.com");
        item.setSubject("Update");
        item.setBody("Hello");
        item.setStatus("PENDING");
        item.setAttempts(0);

        worker.processOne(item, 1000L);
        assertThat(item.getStatus()).isEqualTo("PENDING");
        assertThat(item.getAttempts()).isEqualTo(1);
        assertThat(item.getNextAttemptAtEpoch()).isGreaterThan(1000L);

        worker.processOne(item, 2000L);
        assertThat(item.getStatus()).isEqualTo("PENDING");
        assertThat(item.getAttempts()).isEqualTo(2);

        worker.processOne(item, 3000L);
        assertThat(item.getStatus()).isEqualTo("FAILED");
        assertThat(item.getAttempts()).isEqualTo(3);
    }

    @Test
    void noOpNotificationServiceReportsDisabledTruthfully() {
        NoOpNotificationService noOp = new NoOpNotificationService();
        Customer customer = new Customer();
        customer.setUserId("u1");

        String result = noOp.enqueue(customer, "email", "subj", "body");

        assertThat(noOp.isEnabled()).isFalse();
        assertThat(result).contains("disabled");
    }
}
