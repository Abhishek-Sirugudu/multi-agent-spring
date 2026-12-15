// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api.tools;

import com.cosmos.multiagent.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class ProductSearch {
    private static final Logger logger = LoggerFactory.getLogger(ProductSearch.class);

    private final VectorStore vectorStore;
    private final int topK;
    private final double similarityThreshold;

    public ProductSearch(VectorStore vectorStore, AppProperties props) {
        this.vectorStore = vectorStore;
        this.topK = props.search().topK();
        this.similarityThreshold = props.search().similarityThreshold();
    }

    @Tool(description = "Search for a product in the vector store by text query and optional category filter")
    public String productSearch(
            @ToolParam(description = "Natural-language product search query") String searchText,
            @ToolParam(description = "Optional exact category filter (pass empty string or null for all categories)", required = false) String category) {
        logger.info("Called productSearch() tool");
        SearchRequest.Builder requestBuilder = SearchRequest.builder()
                .query(searchText)
                .topK(topK);
        if (similarityThreshold > 0.0) {
            requestBuilder.similarityThreshold(similarityThreshold);
        }
        if (category != null && !category.isBlank()) {
            requestBuilder.filterExpression(new FilterExpressionBuilder().eq("category", category.trim()).build());
        }
        List<Document> results = this.vectorStore.similaritySearch(requestBuilder.build());
        if (results.isEmpty()) {
            logger.info("No product results found.");
            return "No results found.";
        }
        String formatted = results.stream()
                .map(ProductSearch::formatDocument)
                .collect(Collectors.joining("\n---\n"));
        logger.debug("Product search results:\n{}", formatted);
        return formatted;
    }

    private static String formatDocument(Document doc) {
        Map<String, Object> meta = doc.getMetadata();
        String id = meta != null && meta.get("productId") != null ? String.valueOf(meta.get("productId")) : doc.getId();
        String name = meta != null && meta.get("productName") != null ? String.valueOf(meta.get("productName")) : "";
        String category = meta != null && meta.get("category") != null ? String.valueOf(meta.get("category")) : "";
        String price = meta != null && meta.get("price") != null ? String.valueOf(meta.get("price")) : "";
        String currency = meta != null && meta.get("currency") != null ? String.valueOf(meta.get("currency")) : "USD";
        String description = doc.getText() != null ? doc.getText() : "";
        return String.format("Product ID: %s | Name: %s | Category: %s | Price: %s %s%n%s",
                id, name, category, price, currency, description);
    }
}
