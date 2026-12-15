// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.notifications;

import com.cosmos.multiagent.repository.Customer;

public interface NotificationService {

    boolean isEnabled();

    String enqueue(Customer customer, String channel, String subject, String body);

    void deliver(String recipient, String channel, String subject, String body);
}
