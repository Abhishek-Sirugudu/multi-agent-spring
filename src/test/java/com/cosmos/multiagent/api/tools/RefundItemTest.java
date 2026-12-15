package com.cosmos.multiagent.api.tools;

import com.cosmos.multiagent.repository.PurchaseHistory;
import com.cosmos.multiagent.repository.PurchaseHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundItemTest {

    @Mock
    private PurchaseHistoryRepository purchaseHistoryRepository;

    private RefundItem refundItem;

    @BeforeEach
    void setUp() {
        refundItem = new RefundItem(purchaseHistoryRepository);
    }

    @Test
    void returnsNotFoundForUnknownItem() {
        when(purchaseHistoryRepository.findByUserIdAndItemId("user-1", "999"))
                .thenReturn(List.of());

        String result = refundItem.refundItem("user-1", "999");

        assertThat(result).contains("No refundable purchase of item ID 999");
        verify(purchaseHistoryRepository, never()).save(any());
    }

    @Test
    void rejectsAlreadyRefundedItem() {
        PurchaseHistory refunded = new PurchaseHistory();
        refunded.setId("order-1");
        refunded.setUserId("user-1");
        refunded.setItemId("10");
        refunded.setDateOfRefund("2026-01-01T00:00:00Z");

        when(purchaseHistoryRepository.findByUserIdAndItemId("user-1", "10"))
                .thenReturn(List.of(refunded));

        String result = refundItem.refundItem("user-1", "10");

        assertThat(result).contains("No refundable purchase of item ID 10");
        verify(purchaseHistoryRepository, never()).save(any());
    }

    @Test
    void scopesLookupToRequestingUser() {
        when(purchaseHistoryRepository.findByUserIdAndItemId("other-user", "10"))
                .thenReturn(List.of());

        String result = refundItem.refundItem("other-user", "10");

        assertThat(result).contains("No refundable purchase");
        verify(purchaseHistoryRepository).findByUserIdAndItemId("other-user", "10");
        verify(purchaseHistoryRepository, never()).save(any());
    }

    @Test
    void processesRefundSuccessfully() {
        PurchaseHistory purchase = new PurchaseHistory();
        purchase.setId("order-123");
        purchase.setUserId("user-1");
        purchase.setItemId("10");
        purchase.setDateOfRefund(null);

        when(purchaseHistoryRepository.findByUserIdAndItemId("user-1", "10"))
                .thenReturn(List.of(purchase));

        String result = refundItem.refundItem("user-1", "10");

        assertThat(result).contains("Refund processed for product 10");
        assertThat(purchase.getDateOfRefund()).isNotNull();
        verify(purchaseHistoryRepository).save(purchase);
    }
}
