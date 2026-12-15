package com.cosmos.multiagent.security;

import com.cosmos.multiagent.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PendingActionStoreTest {

    @Mock
    private DynamoDbEnhancedClient enhancedClient;

    @Mock
    private DynamoDbTable<PendingAction> table;

    private PendingActionStore store;
    private final Map<String, PendingAction> inMemory = new HashMap<>();

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        when(enhancedClient.table(eq("PendingAction"), any(TableSchema.class))).thenReturn(table);
        doAnswer(inv -> {
            PendingAction a = inv.getArgument(0);
            inMemory.put(a.getUserId() + "#" + a.getToken(), a);
            return null;
        }).when(table).putItem(any(PendingAction.class));
        when(table.getItem(any(Key.class))).thenAnswer(inv -> {
            Key key = inv.getArgument(0);
            return inMemory.get(key.partitionKeyValue().s() + "#" + key.sortKeyValue().orElseThrow().s());
        });
        when(table.deleteItem(any(Key.class))).thenAnswer(inv -> {
            Key key = inv.getArgument(0);
            return inMemory.remove(key.partitionKeyValue().s() + "#" + key.sortKeyValue().orElseThrow().s());
        });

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
                new AppProperties.Refund(30, java.util.List.of("DEFECTIVE"), true),
                new AppProperties.Payments("none", "", "", "http://localhost:8080/ok", "http://localhost:8080/cancel"),
                new AppProperties.Notifications("none", "", 3));
        store = new PendingActionStore(enhancedClient, props);
    }

    @Test
    void confirmWithoutPrepareFails() {
        Optional<PendingAction> result = store.consume("user-1", "nonexistent-token", "ORDER");
        assertThat(result).isEmpty();
    }

    @Test
    void expiredTokenFails() {
        PendingAction created = store.create("user-1", "ORDER", "10", "summary");
        created.setExpiresAtEpoch(Instant.now().getEpochSecond() - 10);

        Optional<PendingAction> result = store.consume("user-1", created.getToken(), "ORDER");
        assertThat(result).isEmpty();
    }

    @Test
    void reusedTokenFails() {
        PendingAction created = store.create("user-1", "ORDER", "10", "summary");

        assertThat(store.consume("user-1", created.getToken(), "ORDER")).isPresent();
        assertThat(store.consume("user-1", created.getToken(), "ORDER")).isEmpty();
    }

    @Test
    void anotherUsersTokenFails() {
        PendingAction created = store.create("user-1", "ORDER", "10", "summary");

        assertThat(store.consume("user-2", created.getToken(), "ORDER")).isEmpty();
    }
}
