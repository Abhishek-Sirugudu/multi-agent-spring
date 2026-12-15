package com.cosmos.multiagent.agent.orchestrator;

import com.cosmos.multiagent.agent.AgentRegistry;
import com.cosmos.multiagent.agent.memory.DynamoDbChatSession;
import com.cosmos.multiagent.agent.memory.DynamoDbChatTranscript;
import com.cosmos.multiagent.agent.models.ChatReply;
import com.cosmos.multiagent.api.tools.NotifyCustomer;
import com.cosmos.multiagent.api.tools.OrderItem;
import com.cosmos.multiagent.api.tools.ProductSearch;
import com.cosmos.multiagent.api.tools.RefundItem;
import com.cosmos.multiagent.security.PromptShield;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentOrchestratorTest {

    @Mock
    private DynamoDbChatSession chatSession;

    @Mock
    private DynamoDbChatTranscript chatTranscript;

    @Mock
    private ProductSearch productSearch;

    @Mock
    private OrderItem orderItem;

    @Mock
    private RefundItem refundItem;

    @Mock
    private NotifyCustomer notifyCustomer;

    @Test
    void handoffLoopStopsAtMaxHandoffsCap() throws Exception {
        AgentRegistry registry = new AgentRegistry(productSearch, orderItem, refundItem, notifyCustomer);
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(20)
                .build();

        AtomicInteger calls = new AtomicInteger();
        ChatModel fakeModel = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                int n = calls.incrementAndGet();
                return new ChatResponse(List.of(new Generation(new AssistantMessage("reply-" + n))));
            }
        };

        when(chatSession.getActiveAgent("s1", "u1", "default"))
                .thenReturn("Product", "Sales", "Refunds", "Product");

        PromptShield shield = input -> true;
        AgentOrchestrator orchestrator = new AgentOrchestrator(
                registry, chatSession, chatTranscript, chatMemory, fakeModel, shield, 2, 1024);

        ChatReply reply = orchestrator.handleUserInput("help", "s1", "u1", "default");

        assertThat(calls.get()).isEqualTo(2);
        assertThat(reply.agent()).isEqualTo("Sales");
        assertThat(reply.text()).isEqualTo("reply-2");
        verify(chatTranscript).appendTurn("default", "u1", "s1", "help", "Sales", "reply-2");
    }
}
