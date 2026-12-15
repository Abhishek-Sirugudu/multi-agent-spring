// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.agent.memory;

import com.cosmos.multiagent.config.AppProperties;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DynamoDbChatMemoryRepository implements ChatMemoryRepository {

    private final DynamoDbTable<ConversationRecord> table;

    public DynamoDbChatMemoryRepository(DynamoDbEnhancedClient enhancedClient, AppProperties props) {
        this.table = enhancedClient.table(
                props.dynamodb().tables().chatMemory(),
                TableSchema.fromBean(ConversationRecord.class));
    }

    @Override
    public List<String> findConversationIds() {
        return table.scan().items().stream()
                .map(ConversationRecord::getConversationId)
                .toList();
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        ConversationRecord record = table.getItem(Key.builder().partitionValue(conversationId).build());
        if (record == null || record.getMessages() == null) {
            return List.of();
        }
        List<Message> result = new ArrayList<>(record.getMessages().size());
        for (StoredMessage stored : record.getMessages()) {
            result.add(toSpringMessage(stored));
        }
        return result;
    }

    @Override
    public void saveAll(String conversationId, List<Message> messages) {
        ConversationRecord record = new ConversationRecord();
        record.setConversationId(conversationId);
        List<StoredMessage> storedMessages = new ArrayList<>(messages.size());
        for (Message msg : messages) {
            storedMessages.add(fromSpringMessage(msg));
        }
        record.setMessages(storedMessages);
        table.putItem(record);
    }

    @Override
    public void deleteByConversationId(String conversationId) {
        table.deleteItem(Key.builder().partitionValue(conversationId).build());
    }

    private static StoredMessage fromSpringMessage(Message msg) {
        StoredMessage stored = new StoredMessage();
        stored.setMessageType(msg.getMessageType().name());
        stored.setText(msg.getText());
        Map<String, String> stringMeta = new HashMap<>();
        if (msg.getMetadata() != null) {
            msg.getMetadata().forEach((k, v) -> {
                if (v != null) {
                    stringMeta.put(k, String.valueOf(v));
                }
            });
        }
        stored.setMetadata(stringMeta);
        return stored;
    }

    private static Message toSpringMessage(StoredMessage stored) {
        MessageType type = MessageType.valueOf(stored.getMessageType());
        Map<String, Object> metadata = stored.getMetadata() != null
                ? new HashMap<>(stored.getMetadata())
                : new HashMap<>();
        String text = stored.getText() != null ? stored.getText() : "";
        return switch (type) {
            case ASSISTANT -> AssistantMessage.builder().content(text).properties(metadata).build();
            case SYSTEM -> SystemMessage.builder().text(text).metadata(metadata).build();
            default -> UserMessage.builder().text(text).metadata(metadata).build();
        };
    }

    @DynamoDbBean
    public static class ConversationRecord {
        private String conversationId;
        private List<StoredMessage> messages = new ArrayList<>();

        @DynamoDbPartitionKey
        public String getConversationId() {
            return conversationId;
        }

        public void setConversationId(String conversationId) {
            this.conversationId = conversationId;
        }

        public List<StoredMessage> getMessages() {
            return messages;
        }

        public void setMessages(List<StoredMessage> messages) {
            this.messages = messages;
        }
    }

    @DynamoDbBean
    public static class StoredMessage {
        private String messageType;
        private String text;
        private Map<String, String> metadata = new HashMap<>();

        public String getMessageType() {
            return messageType;
        }

        public void setMessageType(String messageType) {
            this.messageType = messageType;
        }

        public String getText() {
            return text;
        }

        public void setText(String text) {
            this.text = text;
        }

        public Map<String, String> getMetadata() {
            return metadata;
        }

        public void setMetadata(Map<String, String> metadata) {
            this.metadata = metadata;
        }
    }
}
