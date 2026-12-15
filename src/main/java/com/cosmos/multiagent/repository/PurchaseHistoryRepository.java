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

@Repository
public class PurchaseHistoryRepository {

    private final DynamoDbTable<PurchaseHistory> table;

    public PurchaseHistoryRepository(DynamoDbEnhancedClient enhancedClient, AppProperties props) {
        this.table = enhancedClient.table(
                props.dynamodb().tables().purchaseHistory(),
                TableSchema.fromBean(PurchaseHistory.class));
    }

    public PurchaseHistory save(PurchaseHistory purchaseHistory) {
        table.putItem(purchaseHistory);
        return purchaseHistory;
    }

    public List<PurchaseHistory> findByUserId(String userId) {
        QueryConditional keyMatch = QueryConditional.keyEqualTo(Key.builder().partitionValue(userId).build());
        return table.query(keyMatch).items().stream().toList();
    }

    public List<PurchaseHistory> findByUserIdAndItemId(String userId, String itemId) {
        return findByUserId(userId).stream()
                .filter(p -> itemId != null && itemId.equals(p.getItemId()))
                .toList();
    }
}
