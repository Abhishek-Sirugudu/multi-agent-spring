// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.agent.memory;

import com.cosmos.multiagent.agent.models.ChatSession;
import com.cosmos.multiagent.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.services.dynamodb.model.DynamoDbException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class DynamoDbChatSession {

    private static final Logger logger = LoggerFactory.getLogger(DynamoDbChatSession.class);

    private final DynamoDbTable<ChatSession> table;

    public DynamoDbChatSession(DynamoDbEnhancedClient enhancedClient, AppProperties props) {
        this.table = enhancedClient.table(
                props.dynamodb().tables().chatSession(),
                TableSchema.fromBean(ChatSession.class));
    }

    private static String partitionKey(String tenantId, String userId) {
        return tenantId + "#" + userId;
    }

    private static Key itemKey(String tenantId, String userId, String sessionId) {
        return Key.builder()
                .partitionValue(partitionKey(tenantId, userId))
                .sortValue(sessionId)
                .build();
    }

    public String createSessionId(String userId, String tenantId) {
        String id = UUID.randomUUID().toString();
        ChatSession session = new ChatSession();
        session.setPk(partitionKey(tenantId, userId));
        session.setId(id);
        session.setTenantId(tenantId);
        session.setUserId(userId);
        session.setSessionId(id);
        session.setActiveAgent("unknown");
        session.setName("New Session");
        session.setUpdatedAt(java.time.Instant.now().toString());
        table.putItem(session);
        return id;
    }

    public boolean patchActiveAgent(String sessionId, String userId, String tenantId, String agentName) {
        try {
            ChatSession session = table.getItem(itemKey(tenantId, userId, sessionId));
            if (session == null) {
                logger.warn("Session not found when patching activeAgent: {}", sessionId);
                return false;
            }
            session.setActiveAgent(agentName);
            table.updateItem(session);
            logger.info("Updated active agent for session {} to {}", sessionId, agentName);
            return true;
        } catch (DynamoDbException e) {
            logger.error("Failed to patch active agent for session {}: {}", sessionId, e.getMessage());
            return false;
        }
    }

    public void patchSessionName(String sessionId, String userId, String tenantId, String sessionName) {
        try {
            ChatSession session = table.getItem(itemKey(tenantId, userId, sessionId));
            if (session == null) {
                logger.warn("Session not found when patching name: {}", sessionId);
                return;
            }
            session.setName(sessionName);
            session.setUpdatedAt(java.time.Instant.now().toString());
            table.updateItem(session);
            logger.info("Updated session name for session {}", sessionId);
        } catch (DynamoDbException e) {
            logger.error("Failed to patch session name for session {}: {}", sessionId, e.getMessage());
        }
    }

    public void patchSessionPreview(String sessionId, String userId, String tenantId, String preview) {
        try {
            ChatSession session = table.getItem(itemKey(tenantId, userId, sessionId));
            if (session == null) {
                return;
            }
            String truncated = preview != null && preview.length() > 100 ? preview.substring(0, 100) + "..." : preview;
            session.setLastMessagePreview(truncated);
            session.setUpdatedAt(java.time.Instant.now().toString());
            table.updateItem(session);
        } catch (DynamoDbException e) {
            logger.error("Failed to patch session preview for session {}: {}", sessionId, e.getMessage());
        }
    }

    public Optional<ChatSession> findOwnedSession(String sessionId, String userId, String tenantId) {
        return Optional.ofNullable(table.getItem(itemKey(tenantId, userId, sessionId)));
    }

    public String getActiveAgent(String sessionId, String userId, String tenantId) {
        ChatSession session = table.getItem(itemKey(tenantId, userId, sessionId));
        if (session == null) {
            throw new SessionNotFoundException(sessionId);
        }
        return session.getActiveAgent();
    }

    public List<ChatSession> getSessions(String userId, String tenantId) {
        QueryConditional query = QueryConditional.keyEqualTo(
                Key.builder().partitionValue(partitionKey(tenantId, userId)).build());
        return table.query(query).items().stream().toList();
    }

    public void deleteSession(String sessionId, String userId, String tenantId) {
        table.deleteItem(itemKey(tenantId, userId, sessionId));
    }
}
