// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api.tools;

import com.cosmos.multiagent.repository.UsersRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class NotifyCustomer {

    private static final Logger logger = LoggerFactory.getLogger(NotifyCustomer.class);

    private final UsersRepository usersRepository;

    public NotifyCustomer(UsersRepository usersRepository) {
        this.usersRepository = usersRepository;
    }

    @Tool(description = "Queue a notification for the authenticated customer via email or phone")
    public String notifyCustomer(
            @ToolParam(description = "Notification method: email or phone") String method,
            ToolContext toolContext) {
        String userId = extractUserId(toolContext);
        if (userId == null) {
            return "ERR_NOT_ALLOWED";
        }
        String correlationId = UUID.randomUUID().toString();
        logger.info("Calling notifyCustomer() tool for method={} [correlationId={}]", method, correlationId);
        try {
            return usersRepository.findByUserId(userId)
                    .map(user -> {
                        if ("email".equalsIgnoreCase(method) && user.getEmail() != null && !user.getEmail().isBlank()) {
                            return "Notification queued via email.";
                        } else if ("phone".equalsIgnoreCase(method) && user.getPhone() != null && !user.getPhone().isBlank()) {
                            return "Notification queued via phone.";
                        } else {
                            return "ERR_NOT_FOUND: No " + method + " contact available.";
                        }
                    })
                    .orElse("ERR_NOT_FOUND: Customer profile not found.");
        } catch (Exception e) {
            logger.error("ERR_INTERNAL [correlationId={}] notifying customer", correlationId, e);
            return "ERR_INTERNAL: Unable to queue notification (ref: " + correlationId + ").";
        }
    }

    private static String extractUserId(ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) {
            return null;
        }
        Object val = toolContext.getContext().get("userId");
        return val != null ? String.valueOf(val) : null;
    }
}
