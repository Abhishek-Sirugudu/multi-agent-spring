// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api;

import com.cosmos.multiagent.agent.memory.DynamoDbChatSession;
import com.cosmos.multiagent.agent.memory.DynamoDbChatTranscript;
import com.cosmos.multiagent.agent.models.ChatMessage;
import com.cosmos.multiagent.agent.models.ChatSession;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SessionService {

    private final DynamoDbChatSession chatSession;
    private final DynamoDbChatTranscript chatTranscript;
    private final ChatMemory chatMemory;

    public SessionService(
            DynamoDbChatSession chatSession,
            DynamoDbChatTranscript chatTranscript,
            ChatMemory chatMemory) {
        this.chatSession = chatSession;
        this.chatTranscript = chatTranscript;
        this.chatMemory = chatMemory;
    }

    public String createSession(String userId, String tenantId) {
        return chatSession.createSessionId(userId, tenantId);
    }

    public List<ChatSession> getSessions(String userId, String tenantId) {
        return chatSession.getSessions(userId, tenantId);
    }

    public List<ChatMessage> getMessages(String tenantId, String userId, String sessionId, int lastN) {
        return chatTranscript.getLastN(tenantId, userId, sessionId, lastN);
    }

    public void deleteSession(String tenantId, String userId, String sessionId) {
        chatTranscript.deleteTranscript(tenantId, userId, sessionId);
        chatMemory.clear(sessionId);
        chatSession.deleteSession(sessionId, userId, tenantId);
    }
}
