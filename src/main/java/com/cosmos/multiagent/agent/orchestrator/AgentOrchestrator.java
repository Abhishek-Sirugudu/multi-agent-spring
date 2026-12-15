// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.agent.orchestrator;

import com.cosmos.multiagent.agent.Agent;
import com.cosmos.multiagent.agent.AgentRegistry;
import com.cosmos.multiagent.agent.memory.DynamoDbChatSession;
import com.cosmos.multiagent.agent.memory.DynamoDbChatTranscript;
import com.cosmos.multiagent.agent.models.ChatReply;
import com.cosmos.multiagent.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class AgentOrchestrator {

    private static final Logger logger = LoggerFactory.getLogger(AgentOrchestrator.class);

    private final AgentRegistry agentRegistry;
    private final ChatMemory chatMemory;
    private final DynamoDbChatSession chatSession;
    private final DynamoDbChatTranscript chatTranscript;
    private final ChatModel chatModel;
    private final ChatClient chatClient;
    private final AgentRouting agentRouting;
    private final int maxHandoffs;

    @Autowired
    public AgentOrchestrator(
            AgentRegistry agentRegistry,
            DynamoDbChatSession chatSession,
            DynamoDbChatTranscript chatTranscript,
            ChatMemory chatMemory,
            ChatModel chatModel,
            AppProperties props) {
        this(agentRegistry, chatSession, chatTranscript, chatMemory, chatModel, props.agents().maxHandoffs());
    }

    AgentOrchestrator(
            AgentRegistry agentRegistry,
            DynamoDbChatSession chatSession,
            DynamoDbChatTranscript chatTranscript,
            ChatMemory chatMemory,
            ChatModel chatModel,
            int maxHandoffs) {
        this.agentRegistry = agentRegistry;
        this.chatSession = chatSession;
        this.chatTranscript = chatTranscript;
        this.chatMemory = chatMemory;
        this.chatModel = chatModel;
        this.chatClient = ChatClient.create(chatModel);
        this.agentRouting = new AgentRouting(this.chatClient);
        this.maxHandoffs = maxHandoffs;
    }

    public ChatReply handleUserInput(String input, String sessionId, String userId, String tenantId) {
        logger.info("Handling input for session id: {}", sessionId);

        String activeAgent = chatSession.getActiveAgent(sessionId, userId, tenantId);
        AgentTransfer agentTransfer = new AgentTransfer(chatSession, sessionId, userId, tenantId);

        if ("unknown".equals(activeAgent)) {
            chatSession.patchSessionName(sessionId, userId, tenantId, summarize(input));
            Map<String, String> routeDescriptions = new LinkedHashMap<>();
            for (Agent agent : agentRegistry.getAll().values()) {
                routeDescriptions.put(agent.name(), agent.description());
            }
            activeAgent = agentRouting.route(input, routeDescriptions);
            chatSession.patchActiveAgent(sessionId, userId, tenantId, activeAgent);
        }

        int hops = 0;
        String currentAgent = activeAgent;
        String lastResponse;
        while (true) {
            lastResponse = runAgentOnce(currentAgent, input, sessionId, agentTransfer);

            String nextAgent = chatSession.getActiveAgent(sessionId, userId, tenantId);
            if (nextAgent.equals(currentAgent)) {
                break;
            }
            if (++hops >= maxHandoffs) {
                logger.warn("Reached max handoffs ({}) for session {}; stopping", maxHandoffs, sessionId);
                break;
            }
            logger.info("Agent transfer during processing (hop {}): {} -> {}", hops, currentAgent, nextAgent);
            currentAgent = nextAgent;
        }

        String finalText = lastResponse != null ? lastResponse : "";
        chatTranscript.appendTurn(tenantId, userId, sessionId, input, currentAgent, finalText);
        return new ChatReply(sessionId, currentAgent, finalText, Instant.now());
    }

    private String runAgentOnce(String agentName, String input, String sessionId, AgentTransfer agentTransfer) {
        logger.info("Agent to use: {}", agentName);
        Agent agent = agentRegistry.get(agentName);
        if (agent == null) {
            throw new IllegalStateException("Unknown agent: " + agentName);
        }
        agentTransfer.setRoutableAgents(agent.routableAgents());

        List<Object> tools = new ArrayList<>(agent.tools());
        tools.add(agentTransfer);

        return ChatClient.builder(chatModel)
                .build()
                .prompt()
                .system(agent.systemPrompt())
                .advisors(spec -> spec
                        .advisors(MessageChatMemoryAdvisor.builder(chatMemory)
                                .order(Integer.MIN_VALUE)
                                .build())
                        .param(ChatMemory.CONVERSATION_ID, sessionId))
                .user(input)
                .tools(tools.toArray())
                .call()
                .content();
    }

    public String summarize(String userMessage) {
        try {
            String promptText = "Summarize this message in 4-6 words as a session title: " + userMessage;
            String response = chatClient.prompt(promptText).call().content();
            if (response != null && !response.isBlank()) {
                return response.replaceAll("[\"\n]", "").trim();
            }
        } catch (Exception e) {
            logger.warn("Failed to summarize session title; falling back to truncated input: {}", e.getMessage());
        }
        if (userMessage == null || userMessage.isBlank()) {
            return "New Session";
        }
        String trimmed = userMessage.trim();
        return trimmed.length() > 40 ? trimmed.substring(0, 40) : trimmed;
    }
}
