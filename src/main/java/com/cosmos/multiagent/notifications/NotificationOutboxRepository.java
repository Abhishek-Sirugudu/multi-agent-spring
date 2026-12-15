// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.notifications;

import com.cosmos.multiagent.config.AppProperties;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

import java.util.List;

@Repository
public class NotificationOutboxRepository {

    private final DynamoDbTable<NotificationOutbox> table;

    public NotificationOutboxRepository(DynamoDbEnhancedClient enhancedClient, AppProperties props) {
        this.table = enhancedClient.table(
                props.dynamodb().tables().notificationOutbox(),
                TableSchema.fromBean(NotificationOutbox.class));
    }

    public NotificationOutbox save(NotificationOutbox outbox) {
        table.putItem(outbox);
        return outbox;
    }

    public List<NotificationOutbox> findDuePending(long nowEpoch) {
        return table.scan().items().stream()
                .filter(item -> "PENDING".equals(item.getStatus()) && item.getNextAttemptAtEpoch() <= nowEpoch)
                .toList();
    }
}
