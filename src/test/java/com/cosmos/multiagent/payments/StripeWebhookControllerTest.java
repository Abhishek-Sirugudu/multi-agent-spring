package com.cosmos.multiagent.payments;

import com.cosmos.multiagent.api.GlobalExceptionHandler;
import com.cosmos.multiagent.repository.Order;
import com.cosmos.multiagent.repository.OrderRepository;
import com.cosmos.multiagent.repository.OrderStatus;
import com.cosmos.multiagent.repository.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StripeWebhookControllerTest {

    @Test
    void badSignatureReturns400AndRepeatedValidEventIsProcessedOnce() throws Exception {
        PaymentGateway gateway = mock(PaymentGateway.class);
        OrderRepository orderRepository = mock(OrderRepository.class);

        StripeWebhookController controller = new StripeWebhookController(gateway, orderRepository);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        when(gateway.verifyWebhook("{}", "bad-sig"))
                .thenThrow(new IllegalArgumentException("Invalid Stripe webhook signature"));

        mockMvc.perform(post("/api/payments/stripe/webhook")
                        .header("Stripe-Signature", "bad-sig")
                        .content("{}"))
                .andExpect(status().isBadRequest());

        Order order = new Order();
        order.setUserId("u1");
        order.setOrderId("ord-1");
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentStatus(PaymentStatus.PENDING);

        PaymentGateway.WebhookEvent validEvent = new PaymentGateway.WebhookEvent(
                "evt-1", "checkout.session.completed", "u1", "ord-1", "pi-1");

        when(gateway.verifyWebhook("{}", "good-sig")).thenReturn(validEvent);
        when(orderRepository.findByUserIdAndOrderId("u1", "ord-1")).thenReturn(Optional.of(order));

        mockMvc.perform(post("/api/payments/stripe/webhook")
                        .header("Stripe-Signature", "good-sig")
                        .content("{}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/payments/stripe/webhook")
                        .header("Stripe-Signature", "good-sig")
                        .content("{}"))
                .andExpect(status().isOk());

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        verify(orderRepository, times(1)).save(any());
    }
}
