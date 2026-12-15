package com.cosmos.multiagent.api.tools;

import com.cosmos.multiagent.repository.PurchaseHistory;
import com.cosmos.multiagent.repository.PurchaseHistoryRepository;
import com.cosmos.multiagent.security.PendingAction;
import com.cosmos.multiagent.security.PendingActionStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundItemTest {

    @Mock
    private PurchaseHistoryRepository purchaseHistoryRepository;

    @Mock
    private PendingActionStore pendingActionStore;

    private RefundItem refundItem;
    private ToolContext user1Context;
    private ToolContext otherUserContext;

    @BeforeEach
    void setUp() {
        refundItem = new RefundItem(purchaseHistoryRepository, pendingActionStore);
        user1Context = new ToolContext(Map.of("userId", "user-1", "tenantId", "default"));
        otherUserContext = new ToolContext(Map.of("userId", "other-user", "tenantId", "default"));
    }

    @Test
    void prepareReturnsNotFoundForUnknownItem() {
        when(purchaseHistoryRepository.findByUserIdAndItemId("user-1", "999"))
                .thenReturn(List.of());

        String result = refundItem.prepareRefund("999", user1Context);

        assertThat(result).startsWith("ERR_NOT_FOUND");
        verify(pendingActionStore, never()).create(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void prepareRejectsAlreadyRefundedItem() {
        PurchaseHistory refunded = new PurchaseHistory();
        refunded.setId("order-1");
        refunded.setUserId("user-1");
        refunded.setItemId("10");
        refunded.setDateOfRefund("2026-01-01T00:00:00Z");

        when(purchaseHistoryRepository.findByUserIdAndItemId("user-1", "10"))
                .thenReturn(List.of(refunded));

        String result = refundItem.prepareRefund("10", user1Context);

        assertThat(result).startsWith("ERR_NOT_FOUND");
        verify(pendingActionStore, never()).create(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void prepareScopesLookupToAuthenticatedUser() {
        when(purchaseHistoryRepository.findByUserIdAndItemId("other-user", "10"))
                .thenReturn(List.of());

        String result = refundItem.prepareRefund("10", otherUserContext);

        assertThat(result).startsWith("ERR_NOT_FOUND");
        verify(purchaseHistoryRepository).findByUserIdAndItemId("other-user", "10");
    }

    @Test
    void confirmFailsWithoutValidTokenAndSucceedsWithValidToken() {
        when(pendingActionStore.consume("user-1", "bad-token", "REFUND"))
                .thenReturn(Optional.empty());

        assertThat(refundItem.confirmRefund("bad-token", user1Context)).startsWith("ERR_INVALID_TOKEN");
        verify(purchaseHistoryRepository, never()).save(any());

        PendingAction action = new PendingAction();
        action.setUserId("user-1");
        action.setToken("tok-1");
        action.setActionType("REFUND");
        action.setItemId("10");

        PurchaseHistory purchase = new PurchaseHistory();
        purchase.setId("order-123");
        purchase.setUserId("user-1");
        purchase.setItemId("10");

        when(pendingActionStore.consume("user-1", "tok-1", "REFUND"))
                .thenReturn(Optional.of(action));
        when(purchaseHistoryRepository.findByUserIdAndItemId("user-1", "10"))
                .thenReturn(List.of(purchase));

        String result = refundItem.confirmRefund("tok-1", user1Context);

        assertThat(result).contains("Refund processed for item 10");
        assertThat(purchase.getDateOfRefund()).isNotNull();
        verify(purchaseHistoryRepository).save(purchase);
    }
}
