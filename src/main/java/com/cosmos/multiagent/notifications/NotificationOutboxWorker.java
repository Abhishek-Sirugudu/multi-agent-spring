// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.notifications;

import com.cosmos.multiagent.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
public class NotificationOutboxWorker {

    private static final Logger logger = LoggerFactory.getLogger(NotificationOutboxWorker.class);

    private final NotificationOutboxRepository outboxRepository;
    private final NotificationService notificationService;
    private final int maxAttempts;

    public NotificationOutboxWorker(
            NotificationOutboxRepository outboxRepository,
            NotificationService notificationService,
            AppProperties props) {
        this.outboxRepository = outboxRepository;
        this.notificationService = notificationService;
        this.maxAttempts = props.notifications().maxAttempts();
    }

    @Scheduled(fixedDelayString = "${app.notifications.poll-interval-ms:30000}")
    public void processPending() {
        if (!notificationService.isEnabled()) {
            return;
        }
        long now = Instant.now().getEpochSecond();
        List<NotificationOutbox> due = outboxRepository.findDuePending(now);
        for (NotificationOutbox item : due) {
            processOne(item, now);
        }
    }

    public void processOne(NotificationOutbox item, long nowEpoch) {
        try {
            notificationService.deliver(item.getRecipient(), item.getChannel(), item.getSubject(), item.getBody());
            item.setStatus("SENT");
            item.setLastError(null);
            outboxRepository.save(item);
        } catch (Exception e) {
            int attempts = item.getAttempts() + 1;
            item.setAttempts(attempts);
            item.setLastError(e.getClass().getSimpleName());
            if (attempts >= maxAttempts) {
                item.setStatus("FAILED");
                logger.error("Notification {} permanently failed after {} attempts", item.getOutboxId(), attempts, e);
            } else {
                long backoffSeconds = (long) Math.pow(2, attempts) * 15L;
                item.setNextAttemptAtEpoch(nowEpoch + backoffSeconds);
                logger.warn("Notification {} attempt {} failed; retrying in {}s", item.getOutboxId(), attempts, backoffSeconds);
            }
            outboxRepository.save(item);
        }
    }
}
