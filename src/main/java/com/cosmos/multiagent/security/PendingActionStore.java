// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.security;

import com.cosmos.multiagent.config.AppProperties;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Component
public class PendingActionStore {

    private static final long TTL_SECONDS = 600L;

    private final DynamoDbTable<PendingAction> table;

    public PendingActionStore(DynamoDbEnhancedClient enhancedClient, AppProperties props) {
        this.table = enhancedClient.table(
                props.dynamodb().tables().pendingAction(),
                TableSchema.fromBean(PendingAction.class));
    }

    public PendingAction create(String userId, String actionType, String itemId, String summary) {
        PendingAction action = new PendingAction();
        action.setUserId(userId);
        action.setToken(UUID.randomUUID().toString());
        action.setActionType(actionType);
        action.setItemId(itemId);
        action.setSummary(summary);
        action.setExpiresAtEpoch(Instant.now().getEpochSecond() + TTL_SECONDS);
        table.putItem(action);
        return action;
    }

    public Optional<PendingAction> consume(String userId, String token, String expectedActionType) {
        if (userId == null || token == null || token.isBlank()) {
            return Optional.empty();
        }
        Key key = Key.builder().partitionValue(userId).sortValue(token.trim()).build();
        PendingAction action = table.getItem(key);
        if (action == null) {
            return Optional.empty();
        }
        table.deleteItem(key);
        if (!expectedActionType.equals(action.getActionType())) {
            return Optional.empty();
        }
        long now = Instant.now().getEpochSecond();
        if (action.getExpiresAtEpoch() == null || action.getExpiresAtEpoch() < now) {
            return Optional.empty();
        }
        return Optional.of(action);
    }
}
