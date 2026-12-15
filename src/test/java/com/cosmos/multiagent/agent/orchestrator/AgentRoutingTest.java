package com.cosmos.multiagent.agent.orchestrator;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AgentRoutingTest {

    private static final Map<String, String> ROUTES = Map.of(
            "Product", "Search products",
            "Sales", "Place orders",
            "Refunds", "Process refunds");

    private static AgentRouting routingWithJson(String json) {
        ChatModel fakeModel = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                return new ChatResponse(java.util.List.of(new Generation(new AssistantMessage(json))));
            }
        };
        return new AgentRouting(ChatClient.create(fakeModel));
    }

    @Test
    void normalisesWrongCaseAndExtraWhitespace() {
        AgentRouting routing = routingWithJson("{\"reasoning\":\"order intent\",\"selection\":\"  sAlEs  \"}");

        String selected = routing.route("I want to buy this", ROUTES);

        assertThat(selected).isEqualTo("Sales");
    }

    @Test
    void fallsBackToDefaultProductOnUnknownRoute() {
        AgentRouting routing = routingWithJson("{\"reasoning\":\"unclear\",\"selection\":\"Billing\"}");

        String selected = routing.route("hello", ROUTES);

        assertThat(selected).isEqualTo("Product");
    }
}
