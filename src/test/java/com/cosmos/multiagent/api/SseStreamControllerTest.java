package com.cosmos.multiagent.api;

import com.cosmos.multiagent.agent.orchestrator.AgentOrchestrator;
import com.cosmos.multiagent.config.AppProperties;
import com.cosmos.multiagent.security.AnonymousDemoFilter;
import com.cosmos.multiagent.security.CurrentUserArgumentResolver;
import com.cosmos.multiagent.security.RateLimitService;
import com.cosmos.multiagent.security.SecurityConfig;
import com.cosmos.multiagent.security.SessionAccessService;
import com.cosmos.multiagent.security.WebMvcConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import reactor.core.publisher.Flux;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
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
class SseStreamControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MultiAgentService multiAgentService;

    @MockitoBean
    private SessionAccessService sessionAccessService;

    @MockitoBean
    private CustomerService customerService;

    @Test
    void streamEndpointEmitsTypedSseEvents() throws Exception {
        AgentOrchestrator orchestrator = mock(AgentOrchestrator.class);
        when(multiAgentService.getOrchestrator()).thenReturn(orchestrator);
        when(orchestrator.streamUserInput(any(), any(), any(), any())).thenReturn(Flux.just(
                ServerSentEvent.<String>builder().event("agent").data("{\"agent\":\"Product\"}").build(),
                ServerSentEvent.<String>builder().event("token").data("{\"token\":\"Hello\"}").build(),
                ServerSentEvent.<String>builder().event("done").data("{\"sessionId\":\"s1\",\"agent\":\"Product\",\"text\":\"Hello\"}").build()));

        MvcResult mvcResult = mockMvc.perform(post("/api/chat/sessions/s1/stream")
                        .param("input", "hi")
                        .with(user("stream-user"))
                        .with(csrf())
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();

        String body = mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(body).contains("event:agent").contains("event:token").contains("event:done");
    }
}
