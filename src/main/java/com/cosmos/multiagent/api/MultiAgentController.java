// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api;

import com.cosmos.multiagent.agent.models.ChatMessage;
import com.cosmos.multiagent.agent.models.ChatReply;
import com.cosmos.multiagent.agent.models.ChatSession;
import com.cosmos.multiagent.agent.orchestrator.AgentOrchestrator;
import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.security.CurrentUser;
import com.cosmos.multiagent.security.RateLimitService;
import com.cosmos.multiagent.security.SessionAccessService;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.List;

@RestController
@RequestMapping("/api/chat")
public class MultiAgentController {

    private final MultiAgentService multiAgentService;
    private final SessionAccessService sessionAccessService;
    private final RateLimitService rateLimitService;
    private final CustomerService customerService;
    private final int maxInputChars;

    public MultiAgentController(
            MultiAgentService multiAgentService,
            SessionAccessService sessionAccessService,
            RateLimitService rateLimitService,
            CustomerService customerService,
            AppProperties props) {
        this.multiAgentService = multiAgentService;
        this.sessionAccessService = sessionAccessService;
        this.rateLimitService = rateLimitService;
        this.customerService = customerService;
        this.maxInputChars = props.chat().maxInputChars();
    }

    @PostMapping("/sessions")
    public String createSession(CurrentUser currentUser) {
        customerService.ensureCustomer(currentUser);
        return multiAgentService.getChatSessionId(currentUser.userId(), currentUser.tenantId());
    }

    @GetMapping("/sessions")
    public List<ChatSession> getSessions(CurrentUser currentUser) {
        return multiAgentService.getChatSessions(currentUser.userId(), currentUser.tenantId());
    }

    @GetMapping("/sessions/{id}/messages")
    public List<ChatMessage> getSession(
            @PathVariable String id,
            @RequestParam(defaultValue = "50") int lastN,
            CurrentUser currentUser) {
        sessionAccessService.requireOwned(id, currentUser);
        return multiAgentService.getChatMessages(currentUser.tenantId(), currentUser.userId(), id, lastN);
    }

    @PostMapping("/sessions/{id}/completion")
    public ChatReply completion(
            @PathVariable String id,
            @RequestParam String input,
            CurrentUser currentUser) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("Input must not be blank");
        }
        if (input.length() > maxInputChars) {
            throw new IllegalArgumentException("Input exceeds maximum length of " + maxInputChars + " characters");
        }
        rateLimitService.checkOrThrow(currentUser.userId());
        sessionAccessService.requireOwned(id, currentUser);
        AgentOrchestrator orchestrator = multiAgentService.getOrchestrator();
        return orchestrator.handleUserInput(input, id, currentUser.userId(), currentUser.tenantId());
    }

    @PostMapping(value = "/sessions/{id}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> stream(
            @PathVariable String id,
            @RequestParam String input,
            CurrentUser currentUser) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("Input must not be blank");
        }
        if (input.length() > maxInputChars) {
            throw new IllegalArgumentException("Input exceeds maximum length of " + maxInputChars + " characters");
        }
        rateLimitService.checkOrThrow(currentUser.userId());
        sessionAccessService.requireOwned(id, currentUser);
        return multiAgentService.getOrchestrator()
                .streamUserInput(input, id, currentUser.userId(), currentUser.tenantId());
    }

    @DeleteMapping("/sessions/{id}")
    public void deleteSession(@PathVariable String id, CurrentUser currentUser) {
        sessionAccessService.requireOwned(id, currentUser);
        multiAgentService.deleteSession(currentUser.tenantId(), currentUser.userId(), id);
    }
}
