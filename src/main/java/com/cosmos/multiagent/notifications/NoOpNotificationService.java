// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.notifications;

import com.cosmos.multiagent.repository.Customer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "app.notifications.provider", havingValue = "none", matchIfMissing = true)
public class NoOpNotificationService implements NotificationService {

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public String enqueue(Customer customer, String channel, String subject, String body) {
        return "Notifications are currently disabled (provider=none). No message was sent.";
    }

    @Override
    public void deliver(String recipient, String channel, String subject, String body) {
        throw new IllegalStateException("Notifications are disabled (provider=none)");
    }
}
