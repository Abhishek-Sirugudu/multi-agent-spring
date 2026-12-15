// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.repository;

import com.cosmos.multiagent.config.AppProperties;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;

import java.util.List;
import java.util.Optional;

@Repository
public class OrderRepository {

    private final DynamoDbTable<Order> table;

    public OrderRepository(DynamoDbEnhancedClient enhancedClient, AppProperties props) {
        this.table = enhancedClient.table(props.dynamodb().tables().order(), TableSchema.fromBean(Order.class));
    }

    public Order save(Order order) {
        table.putItem(order);
        return order;
    }

    public Optional<Order> findByUserIdAndOrderId(String userId, String orderId) {
        return Optional.ofNullable(table.getItem(Key.builder().partitionValue(userId).sortValue(orderId).build()));
    }

    public List<Order> findByUserId(String userId) {
        QueryConditional keyMatch = QueryConditional.keyEqualTo(Key.builder().partitionValue(userId).build());
        return table.query(keyMatch).items().stream().toList();
    }

    public Optional<Order> findByConfirmationToken(String userId, String confirmationToken) {
        return findByUserId(userId).stream()
                .filter(o -> confirmationToken != null && confirmationToken.equals(o.getConfirmationToken()))
                .findFirst();
    }
}
