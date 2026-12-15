package com.cosmos.multiagent.seed;

import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.repository.InventoryRepository;
import com.cosmos.multiagent.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class SeedDataRunnerTest {

    @Mock
    private VectorStore vectorStore;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    @Test
    void productDocumentIdsAreDeterministicAcrossLoads() throws Exception {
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
                new AppProperties.Notifications("none", "", 3));

        SeedDataRunner runner = new SeedDataRunner(vectorStore, productRepository, inventoryRepository, props);

        List<String> firstIds = runner.loadProductDocuments().stream().map(Document::getId).toList();
        List<String> secondIds = runner.loadProductDocuments().stream().map(Document::getId).toList();

        assertThat(firstIds).hasSize(1000);
        assertThat(firstIds).isEqualTo(secondIds);
        assertThat(firstIds).doesNotHaveDuplicates();
    }
}
