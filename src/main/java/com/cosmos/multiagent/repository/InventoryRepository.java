// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.repository;

import com.cosmos.multiagent.config.AppProperties;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

import java.util.Map;
import java.util.Optional;

@Repository
public class InventoryRepository {

    private final DynamoDbClient dynamoDbClient;
    private final DynamoDbTable<Inventory> table;
    private final String tableName;

    public InventoryRepository(
            DynamoDbClient dynamoDbClient,
            DynamoDbEnhancedClient enhancedClient,
            AppProperties props) {
        this.dynamoDbClient = dynamoDbClient;
        this.tableName = props.dynamodb().tables().inventory();
        this.table = enhancedClient.table(this.tableName, TableSchema.fromBean(Inventory.class));
    }

    public Inventory save(Inventory inventory) {
        table.putItem(inventory);
        return inventory;
    }

    public Optional<Inventory> findById(String productId) {
        return Optional.ofNullable(table.getItem(Key.builder().partitionValue(productId).build()));
    }

    /**
     * Atomically decrements available stock and increments reserved & version
     * using a DynamoDB conditional update (available >= qty) so concurrent orders cannot oversell.
     */
    public void decrementStock(String productId, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        UpdateItemRequest request = UpdateItemRequest.builder()
                .tableName(tableName)
                .key(Map.of("id", AttributeValue.fromS(productId)))
                .updateExpression("SET available = available - :qty, reserved = reserved + :qty, version = version + :one")
                .conditionExpression("attribute_exists(id) AND available >= :qty")
                .expressionAttributeValues(Map.of(
                        ":qty", AttributeValue.fromN(String.valueOf(quantity)),
                        ":one", AttributeValue.fromN("1")))
                .build();
        try {
            dynamoDbClient.updateItem(request);
        } catch (ConditionalCheckFailedException e) {
            throw new OutOfStockException(productId, quantity);
        }
    }

    public void restock(String productId, int quantity) {
        if (quantity <= 0) {
            return;
        }
        UpdateItemRequest request = UpdateItemRequest.builder()
                .tableName(tableName)
                .key(Map.of("id", AttributeValue.fromS(productId)))
                .updateExpression("SET available = available + :qty, version = version + :one")
                .conditionExpression("attribute_exists(id)")
                .expressionAttributeValues(Map.of(
                        ":qty", AttributeValue.fromN(String.valueOf(quantity)),
                        ":one", AttributeValue.fromN("1")))
                .build();
        dynamoDbClient.updateItem(request);
    }
}
