// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.repository;

import com.cosmos.multiagent.config.AppProperties;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

import java.util.List;
import java.util.Optional;

@Repository
public class ProductRepository {

    private final DynamoDbTable<Product> table;

    public ProductRepository(DynamoDbEnhancedClient enhancedClient, AppProperties props) {
        this.table = enhancedClient.table(props.dynamodb().tables().product(), TableSchema.fromBean(Product.class));
    }

    public Product save(Product product) {
        table.putItem(product);
        return product;
    }

    public Optional<Product> findById(String id) {
        Product item = table.getItem(Key.builder().partitionValue(id).build());
        return Optional.ofNullable(item);
    }

    public List<Product> findFirstByMetadata_ProductId(String productId) {
        // Product ID is used as the primary key for O(1) point reads
        return findById(productId)
                .map(List::of)
                .orElseGet(List::of);
    }
}
