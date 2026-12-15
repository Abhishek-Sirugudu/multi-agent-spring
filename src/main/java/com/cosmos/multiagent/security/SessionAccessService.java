// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.security;

import com.cosmos.multiagent.agent.memory.DynamoDbChatSession;
import com.cosmos.multiagent.agent.memory.SessionNotFoundException;
import com.cosmos.multiagent.agent.models.ChatSession;
import org.springframework.stereotype.Service;

@Service
public class SessionAccessService {

    private final DynamoDbChatSession chatSession;

    public SessionAccessService(DynamoDbChatSession chatSession) {
        this.chatSession = chatSession;
    }

    public ChatSession requireOwned(String sessionId, CurrentUser currentUser) {
        if (sessionId == null || sessionId.isBlank() || currentUser == null) {
            throw new SessionNotFoundException(String.valueOf(sessionId));
        }
        return chatSession.findOwnedSession(sessionId, currentUser.userId(), currentUser.tenantId())
                .orElseThrow(() -> new SessionNotFoundException(sessionId));
    }
}
