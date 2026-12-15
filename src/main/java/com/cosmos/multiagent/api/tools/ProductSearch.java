// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;

public class ProductSearch {
    private static final Logger logger = LoggerFactory.getLogger(ProductSearch.class);

    private final VectorStore vectorStore;
    private final int topK;

    public ProductSearch(VectorStore vectorStore, int topK) {
        this.vectorStore = vectorStore;
        this.topK = topK;
    }

    @Tool(description = "Search for a product in the vector store by text query")
    String productSearch(String searchText) {
        logger.info("Called productSearch() tool");
        List<Document> results = this.vectorStore
                .similaritySearch(SearchRequest.builder().query(searchText).topK(topK).build());
        results.forEach(result -> logger.debug("Matched product document id: {}", result.getId()));
        if (results.isEmpty()) {
            logger.info("No results found.");
            return "No results found.";
        }
        return results.toString();
    }
}
