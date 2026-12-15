// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api;

import com.cosmos.multiagent.agent.models.ChatMessage;
import com.cosmos.multiagent.agent.models.ChatReply;
import com.cosmos.multiagent.agent.models.ChatSession;
import com.cosmos.multiagent.agent.orchestrator.AgentOrchestrator;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/chat")
public class MultiAgentController {

    private final MultiAgentService multiAgentService;

    public MultiAgentController(MultiAgentService multiAgentService) {
        this.multiAgentService = multiAgentService;
    }

    @PostMapping("/tenant/{tenantId}/user/{userId}/session/{sessionId}/completion")
    public ChatReply completion(
            @RequestParam String input,
            @PathVariable String userId,
            @PathVariable String tenantId,
            @PathVariable String sessionId) {
        AgentOrchestrator orchestrator = multiAgentService.getOrchestrator();
        return orchestrator.handleUserInput(input, sessionId, userId, tenantId);
    }

    @PostMapping("/tenant/{tenantId}/user/{userId}/session")
    public String createSession(@PathVariable String userId, @PathVariable String tenantId) {
        return multiAgentService.getChatSessionId(userId, tenantId);
    }

    @GetMapping("/tenant/{tenantId}/user/{userId}/sessions")
    public List<ChatSession> getSessions(@PathVariable String userId, @PathVariable String tenantId) {
        return multiAgentService.getChatSessions(userId, tenantId);
    }

    @GetMapping("/tenant/{tenantId}/user/{userId}/session/{sessionId}/messages")
    public List<ChatMessage> getSession(
            @PathVariable String userId,
            @PathVariable String tenantId,
            @PathVariable String sessionId,
            @RequestParam(defaultValue = "50") int lastN) {
        return multiAgentService.getChatMessages(tenantId, userId, sessionId, lastN);
    }

    @DeleteMapping("/tenant/{tenantId}/user/{userId}/session/{sessionId}")
    public void deleteSession(
            @PathVariable String userId,
            @PathVariable String tenantId,
            @PathVariable String sessionId) {
        multiAgentService.deleteSession(tenantId, userId, sessionId);
    }
}
