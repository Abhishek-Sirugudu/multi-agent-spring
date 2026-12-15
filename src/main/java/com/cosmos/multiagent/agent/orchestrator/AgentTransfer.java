// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.agent.orchestrator;

import com.cosmos.multiagent.agent.memory.DynamoDbChatSession;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.ArrayList;
import java.util.List;

public class AgentTransfer {

    private final DynamoDbChatSession chatSession;
    private final String sessionId;
    private final String userId;
    private final String tenantId;
    private List<String> routableAgents = new ArrayList<>();

    public AgentTransfer(DynamoDbChatSession chatSession, String sessionId, String userId, String tenantId) {
        this.chatSession = chatSession;
        this.sessionId = sessionId;
        this.userId = userId;
        this.tenantId = tenantId;
    }

    @Tool(description = "Get routable agents")
    public List<String> getRoutableAgents() {
        return routableAgents;
    }

    public void setRoutableAgents(List<String> routableAgents) {
        this.routableAgents = routableAgents != null ? routableAgents : new ArrayList<>();
    }

    @Tool(description = "Transfer agent to another agent")
    public String transferAgent(
            @ToolParam(description = "Target agent name from getRoutableAgents()") String agentName) {
        if (agentName == null || routableAgents.stream().noneMatch(a -> a.equalsIgnoreCase(agentName.trim()))) {
            return "Invalid target agent '" + agentName + "'. Available agents: " + routableAgents;
        }
        String matched = routableAgents.stream()
                .filter(a -> a.equalsIgnoreCase(agentName.trim()))
                .findFirst()
                .orElse(agentName.trim());
        boolean updated = chatSession.patchActiveAgent(this.sessionId, this.userId, this.tenantId, matched);
        if (!updated) {
            return "Failed to transfer to agent " + matched + ".";
        }
        return "Agent transferred to " + matched;
    }
}
