// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api;

import com.cosmos.multiagent.agent.Agent;
import com.cosmos.multiagent.agent.memory.DynamoDbChatSession;
import com.cosmos.multiagent.agent.models.ChatSession;
import com.cosmos.multiagent.agent.orchestrator.AgentOrchestrator;
import com.cosmos.multiagent.api.tools.NotifyCustomer;
import com.cosmos.multiagent.api.tools.OrderItem;
import com.cosmos.multiagent.api.tools.ProductSearch;
import com.cosmos.multiagent.api.tools.RefundItem;
import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.repository.Product;
import com.cosmos.multiagent.repository.ProductRepository;
import com.cosmos.multiagent.repository.PurchaseHistoryRepository;
import com.cosmos.multiagent.repository.User;
import com.cosmos.multiagent.repository.UsersRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class MultiAgentService {

    private static final Logger logger = LoggerFactory.getLogger(MultiAgentService.class);

    @Autowired
    private AppProperties appProperties;

    @Autowired
    private VectorStore vectorStore;

    @Autowired
    private DynamoDbEnhancedClient dynamoDbEnhancedClient;

    @Autowired
    private ChatModel chatModel;

    @Autowired
    private UsersRepository usersRepository;

    @Autowired
    private PurchaseHistoryRepository purchaseHistoryRepository;

    @Autowired
    private ProductRepository productsRepository;

    @Autowired
    private ChatMemoryRepository chatMemoryRepository;

    private AgentOrchestrator orchestrator;
    private DynamoDbChatSession chatSession;
    private ChatMemory chatMemory;

    @PostConstruct
    public void initialize() throws IOException {
        chatSession = new DynamoDbChatSession(dynamoDbEnhancedClient, appProperties);
        chatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .maxMessages(appProperties.memory().maxMessages())
                .build();
        orchestrator = new AgentOrchestrator(
                chatSession,
                chatMemory,
                chatModel,
                appProperties.agents().maxHandoffs());

        List<String> allAgents = List.of("Sales", "Product", "Refunds");

        Agent productAgent = new Agent("Product",
                loadPrompt("prompts/product.txt"),
                List.of(new ProductSearch(vectorStore, appProperties.search().topK())),
                agentTransfersAllowed("Product", allAgents));

        Agent salesAgent = new Agent("Sales",
                loadPrompt("prompts/sales.txt"),
                List.of(new NotifyCustomer(usersRepository),
                        new OrderItem(purchaseHistoryRepository, productsRepository)),
                agentTransfersAllowed("Sales", allAgents));

        Agent refundsAgent = new Agent("Refunds",
                loadPrompt("prompts/refunds.txt"),
                List.of(new NotifyCustomer(usersRepository), new RefundItem(purchaseHistoryRepository)),
                agentTransfersAllowed("Refunds", allAgents));

        orchestrator.registerAgent(productAgent);
        orchestrator.registerAgent(salesAgent);
        orchestrator.registerAgent(refundsAgent);
    }

    private String loadPrompt(String classpathLocation) throws IOException {
        Resource resource = new ClassPathResource(classpathLocation);
        try (InputStream is = resource.getInputStream()) {
            return StreamUtils.copyToString(is, StandardCharsets.UTF_8).trim();
        }
    }

    private List<String> agentTransfersAllowed(String currentAgent, List<String> allAgents) {
        return allAgents.stream().filter(a -> !a.equals(currentAgent)).toList();
    }

    public AgentOrchestrator getOrchestrator() {
        return orchestrator;
    }

    public DynamoDbChatSession getChatSession() {
        return chatSession;
    }

    public ChatMemory getChatMemory() {
        return chatMemory;
    }

    public List<ChatSession> getChatSessions(String userId, String tenantId) {
        return chatSession.getSessions(userId, tenantId);
    }

    public List<Message> getChatSession(String sessionId, int lastN) {
        List<Message> messages = chatMemory.get(sessionId);
        if (lastN > 0 && messages.size() > lastN) {
            return messages.subList(messages.size() - lastN, messages.size());
        }
        return messages;
    }

    public String getChatSessionId(String userId, String tenantId) {
        return chatSession.createSessionId(userId, tenantId);
    }

    public void dataLoad() throws IOException {
        logger.info("Loading sample product and user data...");
        ObjectMapper mapper = new ObjectMapper();
        InputStream inputStream = new ClassPathResource("data/products.json").getInputStream();

        List<Map<String, Object>> products = mapper.readValue(inputStream, new TypeReference<>() {
        });
        List<Document> allDocuments = new ArrayList<>();

        for (Map<String, Object> product : products) {
            String productId = product.get("product_id").toString();
            String productName = product.get("product_name").toString();
            String category = product.get("category").toString();
            String price = product.get("price").toString();

            StringBuilder content = new StringBuilder();
            content.append("Product ID: ").append(productId).append("\n");
            content.append("Product Name: ").append(productName).append("\n");
            content.append("Category: ").append(category).append("\n");
            content.append("Description: ").append(product.get("product_description")).append("\n");
            content.append("Price: ").append(price);

            Map<String, Object> metadata = new HashMap<>();
            metadata.put("productId", productId);
            metadata.put("productName", productName);
            metadata.put("category", category);
            metadata.put("price", price);

            // Deterministic ID makes vectorStore.add() idempotent across reloads
            allDocuments.add(new Document(productId, content.toString(), metadata));

            Product productEntity = new Product();
            productEntity.setId(productId);
            productEntity.setContent(content.toString());
            productEntity.setMetadata(new Product.Metadata(productId, price, category, productName));
            productsRepository.save(productEntity);
        }

        int batchSize = 50;
        int totalBatches = (int) Math.ceil((double) allDocuments.size() / batchSize);
        logger.info("Processing {} documents in {} batches of {}", allDocuments.size(), totalBatches, batchSize);

        for (int i = 0; i < allDocuments.size(); i += batchSize) {
            int end = Math.min(i + batchSize, allDocuments.size());
            List<Document> batch = allDocuments.subList(i, end);
            int batchNum = (i / batchSize) + 1;

            logger.info("Processing batch {}/{} ({} documents)", batchNum, totalBatches, batch.size());
            vectorStore.add(batch);
            logger.info("Completed batch {}/{}", batchNum, totalBatches);

            if (end < allDocuments.size()) {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Data loading interrupted", e);
                }
            }
        }

        User user = new User();
        user.setId("1");
        user.setUserId("1");
        user.setFirstName("John");
        user.setLastName("Doe");
        user.setEmail("email@somebody.com");
        user.setPhone("990-00090000");
        usersRepository.save(user);
        logger.info("Data loaded into OpenSearch vector store and DynamoDB tables.");
    }
}
