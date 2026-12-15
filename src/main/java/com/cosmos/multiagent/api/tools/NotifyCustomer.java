// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api.tools;

import com.cosmos.multiagent.notifications.NotificationService;
import com.cosmos.multiagent.repository.Customer;
import com.cosmos.multiagent.repository.CustomerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class NotifyCustomer {

    private static final Logger logger = LoggerFactory.getLogger(NotifyCustomer.class);

    private final CustomerRepository customerRepository;
    private final NotificationService notificationService;

    public NotifyCustomer(CustomerRepository customerRepository, NotificationService notificationService) {
        this.customerRepository = customerRepository;
        this.notificationService = notificationService;
    }

    @Tool(description = "Enqueue a notification for the authenticated customer via email or phone")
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
            if (!notificationService.isEnabled()) {
                return "Notifications are currently disabled (provider=none). No message was sent.";
            }
            Optional<Customer> customerOpt = customerRepository.findByUserId(userId);
            if (customerOpt.isEmpty()) {
                return "ERR_NOT_FOUND: Customer profile not found.";
            }
            String status = notificationService.enqueue(
                    customerOpt.get(),
                    method,
                    "Order & Support Update",
                    "Your recent request has been processed.");
            if ("queued".equals(status)) {
                return "Notification queued via " + method + ".";
            }
            return status;
        } catch (Exception e) {
            logger.error("ERR_INTERNAL [correlationId={}] notifying customer", correlationId, e);
            return "ERR_INTERNAL: Unable to queue notification (ref: " + correlationId + ").";
        }
    }

    private static String extractUserId(ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) return null;
        Object val = toolContext.getContext().get("userId");
        return val != null ? String.valueOf(val) : null;
    }
}
