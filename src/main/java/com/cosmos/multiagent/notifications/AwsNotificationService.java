// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.notifications;

import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.repository.Customer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.ses.SesClient;
import software.amazon.awssdk.services.ses.model.Body;
import software.amazon.awssdk.services.ses.model.Content;
import software.amazon.awssdk.services.ses.model.Destination;
import software.amazon.awssdk.services.ses.model.Message;
import software.amazon.awssdk.services.ses.model.SendEmailRequest;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

import java.time.Instant;
import java.util.UUID;

@Service
@ConditionalOnProperty(name = "app.notifications.provider", havingValue = "aws")
public class AwsNotificationService implements NotificationService {

    private static final long OUTBOX_TTL_SECONDS = 7L * 24 * 3600;

    private final NotificationOutboxRepository outboxRepository;
    private final SesClient sesClient;
    private final SnsClient snsClient;
    private final String sesFromAddress;

    public AwsNotificationService(NotificationOutboxRepository outboxRepository, AppProperties props) {
        this.outboxRepository = outboxRepository;
        this.sesFromAddress = props.notifications().sesFromAddress();
        if (this.sesFromAddress == null || this.sesFromAddress.isBlank()) {
            throw new IllegalStateException("app.notifications.ses-from-address must be set when app.notifications.provider=aws");
        }
        Region region = Region.of(props.aws().region());
        this.sesClient = SesClient.builder()
                .region(region)
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
        this.snsClient = SnsClient.builder()
                .region(region)
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String enqueue(Customer customer, String channel, String subject, String body) {
        String recipient = "email".equalsIgnoreCase(channel) ? customer.getEmail() : customer.getPhone();
        if (recipient == null || recipient.isBlank()) {
            return "ERR_NOT_FOUND: No " + channel + " contact available.";
        }
        long now = Instant.now().getEpochSecond();
        NotificationOutbox outbox = new NotificationOutbox();
        outbox.setUserId(customer.getUserId());
        outbox.setOutboxId(UUID.randomUUID().toString());
        outbox.setChannel(channel.toLowerCase());
        outbox.setRecipient(recipient);
        outbox.setSubject(subject);
        outbox.setBody(body);
        outbox.setStatus("PENDING");
        outbox.setAttempts(0);
        outbox.setNextAttemptAtEpoch(now);
        outbox.setTtlEpoch(now + OUTBOX_TTL_SECONDS);
        outboxRepository.save(outbox);
        return "queued";
    }

    @Override
    public void deliver(String recipient, String channel, String subject, String body) {
        if ("email".equalsIgnoreCase(channel)) {
            sesClient.sendEmail(SendEmailRequest.builder()
                    .source(sesFromAddress)
                    .destination(Destination.builder().toAddresses(recipient).build())
                    .message(Message.builder()
                            .subject(Content.builder().data(subject).build())
                            .body(Body.builder().text(Content.builder().data(body).build()).build())
                            .build())
                    .build());
        } else if ("phone".equalsIgnoreCase(channel)) {
            snsClient.publish(PublishRequest.builder()
                    .phoneNumber(recipient)
                    .message(body)
                    .build());
        } else {
            throw new IllegalArgumentException("Unsupported notification channel: " + channel);
        }
    }
}
