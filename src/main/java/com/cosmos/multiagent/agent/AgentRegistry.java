// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.agent;

import com.cosmos.multiagent.api.tools.NotifyCustomer;
import com.cosmos.multiagent.api.tools.OrderItem;
import com.cosmos.multiagent.api.tools.ProductSearch;
import com.cosmos.multiagent.api.tools.RefundItem;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class AgentRegistry {

    private final Map<String, Agent> agents = new LinkedHashMap<>();

    public AgentRegistry(
            ProductSearch productSearch,
            OrderItem orderItem,
            RefundItem refundItem,
            NotifyCustomer notifyCustomer) throws IOException {
        List<String> allAgents = List.of("Sales", "Product", "Refunds");

        register(new Agent(
                "Product",
                "Helps customers search and discover products in the catalogue.",
                loadPrompt("prompts/product.txt"),
                List.of(productSearch),
                otherAgents("Product", allAgents)));

        register(new Agent(
                "Sales",
                "Places new product orders and sends order notifications.",
                loadPrompt("prompts/sales.txt"),
                List.of(notifyCustomer, orderItem),
                otherAgents("Sales", allAgents)));

        register(new Agent(
                "Refunds",
                "Processes item refunds and sends refund notifications.",
                loadPrompt("prompts/refunds.txt"),
                List.of(notifyCustomer, refundItem),
                otherAgents("Refunds", allAgents)));
    }

    private void register(Agent agent) {
        agents.put(agent.name(), agent);
    }

    public Agent get(String name) {
        return agents.get(name);
    }

    public Map<String, Agent> getAll() {
        return Map.copyOf(agents);
    }

    private static List<String> otherAgents(String current, List<String> all) {
        return all.stream().filter(a -> !a.equals(current)).toList();
    }

    private static String loadPrompt(String classpathLocation) throws IOException {
        Resource resource = new ClassPathResource(classpathLocation);
        try (InputStream is = resource.getInputStream()) {
            return StreamUtils.copyToString(is, StandardCharsets.UTF_8).trim();
        }
    }
}
