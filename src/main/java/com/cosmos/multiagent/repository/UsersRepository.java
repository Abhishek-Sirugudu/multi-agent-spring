// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.repository;

import com.cosmos.multiagent.config.AppProperties;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

import java.util.Optional;

@Repository
public class UsersRepository {

    private final DynamoDbTable<User> table;

    public UsersRepository(DynamoDbEnhancedClient enhancedClient, AppProperties props) {
        this.table = enhancedClient.table(props.dynamodb().tables().user(), TableSchema.fromBean(User.class));
    }

    public User save(User user) {
        table.putItem(user);
        return user;
    }

    public Optional<User> findByUserId(String userId) {
        User item = table.getItem(Key.builder().partitionValue(userId).build());
        return Optional.ofNullable(item);
    }
}
