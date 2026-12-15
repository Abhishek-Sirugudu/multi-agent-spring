// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.agent.orchestrator;

import com.cosmos.multiagent.agent.Agent;
import com.cosmos.multiagent.agent.memory.DynamoDbChatSession;
import com.cosmos.multiagent.agent.models.ChatReply;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatModel;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class AgentOrchestrator {

    private static final Logger logger = LoggerFactory.getLogger(AgentOrchestrator.class);

    private final Map<String, Agent> agents = new ConcurrentHashMap<>();
    private final ChatMemory chatMemory;
    private final DynamoDbChatSession chatSession;
    private final ChatModel chatModel;
    private final ChatClient chatClient;
    private final AgentRouting agentRouting;
    private final int maxHandoffs;

    public AgentOrchestrator(
            DynamoDbChatSession chatSession,
            ChatMemory chatMemory,
            ChatModel chatModel,
            int maxHandoffs) {
        this.chatSession = chatSession;
        this.chatMemory = chatMemory;
        this.chatModel = chatModel;
        this.chatClient = ChatClient.create(chatModel);
        this.agentRouting = new AgentRouting(this.chatClient);
        this.maxHandoffs = maxHandoffs;
    }

    public void registerAgent(Agent agent) {
        agents.put(agent.name(), agent);
    }

    public ChatReply handleUserInput(String input, String sessionId, String userId, String tenantId) {
        logger.info("Handling input for session id: {}", sessionId);

        String activeAgent = chatSession.getActiveAgent(sessionId, userId, tenantId);
        AgentTransfer agentTransfer = new AgentTransfer(chatSession, sessionId, userId, tenantId);

        if ("unknown".equals(activeAgent)) {
            chatSession.patchSessionName(sessionId, userId, tenantId, summarize(input));
            Map<String, String> routes = new HashMap<>();
            for (Agent agent : agents.values()) {
                routes.put(agent.name(), agent.systemPrompt());
            }
            activeAgent = agentRouting.route(input, routes);
            chatSession.patchActiveAgent(sessionId, userId, tenantId, activeAgent);
        }

        int hops = 0;
        String currentAgent = activeAgent;
        String lastResponse = "";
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
            deduplicateUserMessageBeforeHandoff(sessionId);
            currentAgent = nextAgent;
        }

        return new ChatReply(sessionId, currentAgent, lastResponse != null ? lastResponse : "", Instant.now());
    }

    private String runAgentOnce(String agentName, String input, String sessionId, AgentTransfer agentTransfer) {
        logger.info("Agent to use: {}", agentName);
        Agent agent = agents.get(agentName);
        if (agent == null) {
            throw new IllegalStateException("Unknown agent: " + agentName);
        }
        agentTransfer.setRoutableAgents(agent.routableAgents());

        List<Object> tools = new ArrayList<>(agent.tools());
        tools.add(agentTransfer);

        String content = ChatClient.builder(chatModel)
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

        List<Message> messages = chatMemory.get(sessionId);
        if (!messages.isEmpty()) {
            Message lastMessage = messages.get(messages.size() - 1);
            if (lastMessage.getMetadata() != null) {
                lastMessage.getMetadata().put("agent", agentName);
                chatMemory.clear(sessionId);
                chatMemory.add(sessionId, messages);
            }
        }
        return content;
    }

    private void deduplicateUserMessageBeforeHandoff(String sessionId) {
        List<Message> allMessages = new ArrayList<>(chatMemory.get(sessionId));
        if (allMessages.size() >= 2
                && allMessages.get(allMessages.size() - 2).getMessageType() == MessageType.USER) {
            allMessages.remove(allMessages.size() - 2);
            chatMemory.clear(sessionId);
            allMessages.forEach(msg -> chatMemory.add(sessionId, msg));
        }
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
