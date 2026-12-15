// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api;

import com.cosmos.multiagent.agent.models.ChatMessage;
import com.cosmos.multiagent.agent.models.ChatSession;
import com.cosmos.multiagent.agent.orchestrator.AgentOrchestrator;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MultiAgentService {

    private final AgentOrchestrator orchestrator;
    private final SessionService sessionService;

    public MultiAgentService(AgentOrchestrator orchestrator, SessionService sessionService) {
        this.orchestrator = orchestrator;
        this.sessionService = sessionService;
    }

    public AgentOrchestrator getOrchestrator() {
        return orchestrator;
    }

    public List<ChatSession> getChatSessions(String userId, String tenantId) {
        return sessionService.getSessions(userId, tenantId);
    }

    public List<ChatMessage> getChatMessages(String tenantId, String userId, String sessionId, int lastN) {
        return sessionService.getMessages(tenantId, userId, sessionId, lastN);
    }

    public String getChatSessionId(String userId, String tenantId) {
        return sessionService.createSession(userId, tenantId);
    }

    public void deleteSession(String tenantId, String userId, String sessionId) {
        sessionService.deleteSession(tenantId, userId, sessionId);
    }
}
