package com.cosmos.multiagent.agent.orchestrator;

import com.cosmos.multiagent.agent.memory.DynamoDbChatSession;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentTransferTest {

    @Mock
    private DynamoDbChatSession chatSession;

    @Test
    void rejectsInvalidTargetAgent() {
        AgentTransfer transfer = new AgentTransfer(chatSession, "s1", "u1", "default");
        transfer.setRoutableAgents(List.of("Sales", "Refunds"));

        String result = transfer.transferAgent("Billing");

        assertThat(result).contains("Invalid target agent");
        verify(chatSession, never()).patchActiveAgent(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void reportsFailureWhenPatchFails() {
        AgentTransfer transfer = new AgentTransfer(chatSession, "s1", "u1", "default");
        transfer.setRoutableAgents(List.of("Sales", "Refunds"));
        when(chatSession.patchActiveAgent("s1", "u1", "default", "Sales")).thenReturn(false);

        String result = transfer.transferAgent("sales");

        assertThat(result).contains("Failed to transfer");
    }

    @Test
    void succeedsOnValidTargetAgent() {
        AgentTransfer transfer = new AgentTransfer(chatSession, "s1", "u1", "default");
        transfer.setRoutableAgents(List.of("Sales", "Refunds"));
        when(chatSession.patchActiveAgent("s1", "u1", "default", "Sales")).thenReturn(true);

        String result = transfer.transferAgent("sales");

        assertThat(result).isEqualTo("Agent transferred to Sales");
    }
}
