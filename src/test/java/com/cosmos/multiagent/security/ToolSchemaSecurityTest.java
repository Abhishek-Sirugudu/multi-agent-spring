package com.cosmos.multiagent.security;

import com.cosmos.multiagent.agent.orchestrator.AgentTransfer;
import com.cosmos.multiagent.api.tools.NotifyCustomer;
import com.cosmos.multiagent.api.tools.OrderItem;
import com.cosmos.multiagent.api.tools.ProductSearch;
import com.cosmos.multiagent.api.tools.RefundItem;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.annotation.Tool;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ToolSchemaSecurityTest {

    @Test
    void noToolMethodExposesUserIdOrTenantIdParameter() {
        List<Class<?>> toolClasses = List.of(
                ProductSearch.class,
                OrderItem.class,
                RefundItem.class,
                NotifyCustomer.class,
                AgentTransfer.class);

        for (Class<?> clazz : toolClasses) {
            for (Method method : clazz.getDeclaredMethods()) {
                if (method.isAnnotationPresent(Tool.class)) {
                    for (Parameter param : method.getParameters()) {
                        assertThat(param.getName())
                                .as("Parameter %s on %s#%s", param.getName(), clazz.getSimpleName(), method.getName())
                                .isNotIn("userId", "tenantId");
                    }
                }
            }
        }
    }
}
