// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.seed;

import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.repository.Product;
import com.cosmos.multiagent.repository.ProductRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@Profile("seed")
public class SeedDataRunner implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(SeedDataRunner.class);
    private static final int MAX_RETRIES = 3;

    private final VectorStore vectorStore;
    private final ProductRepository productRepository;
    private final AppProperties props;

    public SeedDataRunner(VectorStore vectorStore, ProductRepository productRepository, AppProperties props) {
        this.vectorStore = vectorStore;
        this.productRepository = productRepository;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        seedProducts();
    }

    public List<Document> loadProductDocuments() throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream inputStream = new ClassPathResource("data/products.json").getInputStream()) {
            List<Map<String, Object>> products = mapper.readValue(inputStream, new TypeReference<>() {});
            List<Document> allDocuments = new ArrayList<>(products.size());
            for (Map<String, Object> product : products) {
                String productId = String.valueOf(product.get("product_id"));
                String productName = String.valueOf(product.get("product_name"));
                String category = String.valueOf(product.get("category"));
                String price = String.valueOf(product.get("price"));

                String content = "Product ID: " + productId + "\n"
                        + "Product Name: " + productName + "\n"
                        + "Category: " + category + "\n"
                        + "Description: " + product.get("product_description") + "\n"
                        + "Price: " + price;

                Map<String, Object> metadata = new HashMap<>();
                metadata.put("productId", productId);
                metadata.put("productName", productName);
                metadata.put("category", category);
                metadata.put("price", price);

                // Deterministic document ID ensures idempotent upserts across reloads
                allDocuments.add(new Document(productId, content, metadata));
            }
            return allDocuments;
        }
    }

    public void seedProducts() throws IOException {
        List<Document> documents = loadProductDocuments();
        for (Document doc : documents) {
            Product entity = new Product();
            entity.setId(doc.getId());
            entity.setContent(doc.getText());
            entity.setMetadata(new Product.Metadata(
                    String.valueOf(doc.getMetadata().get("productId")),
                    String.valueOf(doc.getMetadata().get("price")),
                    String.valueOf(doc.getMetadata().get("category")),
                    String.valueOf(doc.getMetadata().get("productName"))));
            productRepository.save(entity);
        }

        int batchSize = props.seed().batchSize();
        long delayMs = props.seed().batchDelayMs();
        int totalBatches = (int) Math.ceil((double) documents.size() / batchSize);
        logger.info("Seeding {} product documents in {} batches of {}", documents.size(), totalBatches, batchSize);

        for (int i = 0; i < documents.size(); i += batchSize) {
            int end = Math.min(i + batchSize, documents.size());
            List<Document> batch = documents.subList(i, end);
            int batchNum = (i / batchSize) + 1;

            addBatchWithRetry(batch, batchNum, totalBatches);

            if (end < documents.size() && delayMs > 0) {
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Seeding interrupted", e);
                }
            }
        }
        logger.info("Completed seeding {} products.", documents.size());
    }

    private void addBatchWithRetry(List<Document> batch, int batchNum, int totalBatches) {
        long backoffMs = 2000L;
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                vectorStore.add(batch);
                logger.info("Completed batch {}/{}", batchNum, totalBatches);
                return;
            } catch (Exception e) {
                if (attempt == MAX_RETRIES) {
                    throw e;
                }
                logger.warn("Batch {}/{} attempt {} failed ({}); retrying in {} ms",
                        batchNum, totalBatches, attempt, e.getMessage(), backoffMs);
                try {
                    Thread.sleep(backoffMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Seeding retry interrupted", ie);
                }
                backoffMs *= 2;
            }
        }
    }
}
