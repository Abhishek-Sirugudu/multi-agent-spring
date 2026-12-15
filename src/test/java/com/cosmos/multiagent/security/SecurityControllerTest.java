package com.cosmos.multiagent.security;

import com.cosmos.multiagent.agent.memory.SessionNotFoundException;
import com.cosmos.multiagent.agent.models.ChatReply;
import com.cosmos.multiagent.agent.orchestrator.AgentOrchestrator;
import com.cosmos.multiagent.api.GlobalExceptionHandler;
import com.cosmos.multiagent.api.MultiAgentController;
import com.cosmos.multiagent.api.MultiAgentService;
import com.cosmos.multiagent.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = MultiAgentController.class)
@Import({
        SecurityConfig.class,
        WebMvcConfig.class,
        CurrentUserArgumentResolver.class,
        AnonymousDemoFilter.class,
        RateLimitService.class,
        GlobalExceptionHandler.class
})
@EnableConfigurationProperties(AppProperties.class)
class SecurityControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MultiAgentService multiAgentService;

    @MockitoBean
    private SessionAccessService sessionAccessService;

    @MockitoBean
    private com.cosmos.multiagent.api.CustomerService customerService;

    @Test
    void unauthenticatedApiReturns401() throws Exception {
        mockMvc.perform(get("/api/chat/sessions"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void accessingAnotherUsersSessionReturns404() throws Exception {
        when(sessionAccessService.requireOwned(eq("session-b"), any()))
                .thenThrow(new SessionNotFoundException("session-b"));

        mockMvc.perform(get("/api/chat/sessions/session-b/messages")
                        .with(user("user-a")))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/chat/sessions/session-b/completion")
                        .param("input", "hello")
                        .with(user("user-a"))
                        .with(csrf()))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/chat/sessions/session-b")
                        .with(user("user-a"))
                        .with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void oversizedInputReturns400() throws Exception {
        String tooLong = "a".repeat(2001);

        mockMvc.perform(post("/api/chat/sessions/s1/completion")
                        .param("input", tooLong)
                        .with(user("user-validation"))
                        .with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void twentyFirstRequestInMinuteReturns429WithRetryAfter() throws Exception {
        AgentOrchestrator orchestrator = mock(AgentOrchestrator.class);
        when(multiAgentService.getOrchestrator()).thenReturn(orchestrator);
        when(orchestrator.handleUserInput(any(), any(), any(), any()))
                .thenReturn(new ChatReply("s1", "Product", "ok", Instant.now()));

        for (int i = 0; i < 20; i++) {
            mockMvc.perform(post("/api/chat/sessions/s1/completion")
                            .param("input", "hello")
                            .with(user("rate-limit-user"))
                            .with(csrf()))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/chat/sessions/s1/completion")
                        .param("input", "hello")
                        .with(user("rate-limit-user"))
                        .with(csrf()))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }
}
