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
public class CustomerRepository {

    private final DynamoDbTable<Customer> table;

    public CustomerRepository(DynamoDbEnhancedClient enhancedClient, AppProperties props) {
        this.table = enhancedClient.table(props.dynamodb().tables().customer(), TableSchema.fromBean(Customer.class));
    }

    public Customer save(Customer customer) {
        table.putItem(customer);
        return customer;
    }

    public Optional<Customer> findByUserId(String userId) {
        Customer item = table.getItem(Key.builder().partitionValue(userId).build());
        return Optional.ofNullable(item);
    }
}
