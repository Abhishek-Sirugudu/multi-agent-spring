// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api.tools;

import com.cosmos.multiagent.repository.UsersRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class NotifyCustomer {

    private final UsersRepository usersRepository;

    private static final Logger logger = LoggerFactory.getLogger(NotifyCustomer.class);

    public NotifyCustomer(UsersRepository usersRepository) {
        this.usersRepository = usersRepository;
    }

    @Tool(description = "Notify a customer via email or phone")
    public String notifyCustomer(
            @ToolParam(description = "Customer user ID") String userId,
            @ToolParam(description = "Notification method: email or phone") String method) {
        logger.info("Calling notifyCustomer() tool for userId={}, method={}", userId, method);
        try {
            return usersRepository.findByUserId(userId)
                    .map(user -> {
                        String email = user.getEmail();
                        String phone = user.getPhone();

                        if ("email".equalsIgnoreCase(method) && email != null && !email.isBlank()) {
                            return String.format("Sent email notification to user ID %s.", userId);
                        } else if ("phone".equalsIgnoreCase(method) && phone != null && !phone.isBlank()) {
                            return String.format("Sent phone notification to user ID %s.", userId);
                        } else {
                            return String.format("No %s contact available for user ID %s.", method, userId);
                        }
                    })
                    .orElse(String.format("User ID %s not found.", userId));
        } catch (Exception e) {
            logger.error("Error notifying customer userId={}", userId, e);
            return "An error occurred while sending the notification.";
        }
    }
}
