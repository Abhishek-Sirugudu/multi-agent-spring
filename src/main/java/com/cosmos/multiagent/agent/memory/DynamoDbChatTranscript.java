// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.agent.memory;

import com.cosmos.multiagent.agent.models.ChatMessage;
import com.cosmos.multiagent.config.AppProperties;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;

import java.time.Instant;
import java.util.List;

@Component
public class DynamoDbChatTranscript {

    private final DynamoDbTable<TranscriptEntry> table;

    public DynamoDbChatTranscript(DynamoDbEnhancedClient enhancedClient, AppProperties props) {
        this.table = enhancedClient.table(
                props.dynamodb().tables().chatTranscript(),
                TableSchema.fromBean(TranscriptEntry.class));
    }

    private static String partitionKey(String tenantId, String userId, String sessionId) {
        return tenantId + "#" + userId + "#" + sessionId;
    }

    public void appendTurn(
            String tenantId,
            String userId,
            String sessionId,
            String userText,
            String agentName,
            String assistantText) {
        String pk = partitionKey(tenantId, userId, sessionId);
        long nextSeq = findLastSequence(pk) + 1L;
        Instant now = Instant.now();

        TranscriptEntry userEntry = new TranscriptEntry();
        userEntry.setPk(pk);
        userEntry.setSeq(nextSeq);
        userEntry.setRole("user");
        userEntry.setAgent("user");
        userEntry.setText(userText);
        userEntry.setTimestamp(now.toString());
        table.putItem(userEntry);

        TranscriptEntry assistantEntry = new TranscriptEntry();
        assistantEntry.setPk(pk);
        assistantEntry.setSeq(nextSeq + 1L);
        assistantEntry.setRole(agentName);
        assistantEntry.setAgent(agentName);
        assistantEntry.setText(assistantText);
        assistantEntry.setTimestamp(now.plusMillis(1).toString());
        table.putItem(assistantEntry);
    }

    public List<ChatMessage> getLastN(String tenantId, String userId, String sessionId, int lastN) {
        String pk = partitionKey(tenantId, userId, sessionId);
        QueryConditional keyMatch = QueryConditional.keyEqualTo(Key.builder().partitionValue(pk).build());
        List<TranscriptEntry> all = table.query(QueryEnhancedRequest.builder()
                        .queryConditional(keyMatch)
                        .scanIndexForward(true)
                        .build())
                .items()
                .stream()
                .toList();

        int start = (lastN > 0 && all.size() > lastN) ? all.size() - lastN : 0;
        return all.subList(start, all.size()).stream()
                .map(e -> new ChatMessage(
                        e.getAgent() != null ? e.getAgent() : e.getRole(),
                        e.getText(),
                        e.getTimestamp()))
                .toList();
    }

    public void deleteTranscript(String tenantId, String userId, String sessionId) {
        String pk = partitionKey(tenantId, userId, sessionId);
        QueryConditional keyMatch = QueryConditional.keyEqualTo(Key.builder().partitionValue(pk).build());
        table.query(keyMatch).items().forEach(entry ->
                table.deleteItem(Key.builder().partitionValue(pk).sortValue(entry.getSeq()).build()));
    }

    private long findLastSequence(String pk) {
        QueryConditional keyMatch = QueryConditional.keyEqualTo(Key.builder().partitionValue(pk).build());
        return table.query(QueryEnhancedRequest.builder()
                        .queryConditional(keyMatch)
                        .scanIndexForward(false)
                        .limit(1)
                        .build())
                .items()
                .stream()
                .findFirst()
                .map(TranscriptEntry::getSeq)
                .orElse(0L);
    }

    @DynamoDbBean
    public static class TranscriptEntry {
        private String pk;
        private Long seq;
        private String role;
        private String agent;
        private String text;
        private String timestamp;

        @DynamoDbPartitionKey
        public String getPk() {
            return pk;
        }

        public void setPk(String pk) {
            this.pk = pk;
        }

        @DynamoDbSortKey
        public Long getSeq() {
            return seq;
        }

        public void setSeq(Long seq) {
            this.seq = seq;
        }

        public String getRole() {
            return role;
        }

        public void setRole(String role) {
            this.role = role;
        }

        public String getAgent() {
            return agent;
        }

        public void setAgent(String agent) {
            this.agent = agent;
        }

        public String getText() {
            return text;
        }

        public void setText(String text) {
            this.text = text;
        }

        public String getTimestamp() {
            return timestamp;
        }

        public void setTimestamp(String timestamp) {
            this.timestamp = timestamp;
        }
    }
}
