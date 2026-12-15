package com.cosmos.multiagent.api.tools;

import com.cosmos.multiagent.api.RefundService;
import com.cosmos.multiagent.repository.Order;
import com.cosmos.multiagent.repository.OrderStatus;
import com.cosmos.multiagent.security.PendingAction;
import com.cosmos.multiagent.security.PendingActionStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundItemTest {

    @Mock
    private RefundService refundService;

    @Mock
    private PendingActionStore pendingActionStore;

    private RefundItem refundItem;
    private ToolContext user1Context;

    @BeforeEach
    void setUp() {
        refundItem = new RefundItem(refundService, pendingActionStore);
        user1Context = new ToolContext(Map.of("userId", "user-1", "tenantId", "default"));
    }

    @Test
    void prepareReturnsErrorWhenNotEligible() {
        when(refundService.prepareCheck("user-1", "ord-999", null))
                .thenThrow(new IllegalArgumentException("Order not found: ord-999"));

        String result = refundItem.prepareRefund("ord-999", null, user1Context);

        assertThat(result).startsWith("ERR_NOT_ELIGIBLE");
        verify(pendingActionStore, never()).create(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void confirmFailsWithoutValidTokenAndSucceedsWithValidToken() {
        when(pendingActionStore.consume("user-1", "bad-token", "REFUND"))
                .thenReturn(Optional.empty());

        assertThat(refundItem.confirmRefund("bad-token", null, user1Context)).startsWith("ERR_INVALID_TOKEN");

        PendingAction action = new PendingAction();
        action.setUserId("user-1");
        action.setToken("tok-1");
        action.setActionType("REFUND");
        action.setItemId("ord-123");

        Order refunded = new Order();
        refunded.setOrderId("ord-123");
        refunded.setStatus(OrderStatus.REFUNDED);
        refunded.setRefundId("ref-1");
        refunded.setTotal(new BigDecimal("19.99"));

        when(pendingActionStore.consume("user-1", "tok-1", "REFUND"))
                .thenReturn(Optional.of(action));
        when(refundService.confirmRefund("user-1", "ord-123", null))
                .thenReturn(refunded);

        String result = refundItem.confirmRefund("tok-1", null, user1Context);

        assertThat(result).contains("Refund processed for order ord-123").contains("ref-1");
    }
}
