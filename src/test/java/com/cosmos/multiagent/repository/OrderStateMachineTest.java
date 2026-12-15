package com.cosmos.multiagent.repository;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderStateMachineTest {

    @Test
    void allowsValidTransitions() {
        Order order = new Order();
        order.setStatus(OrderStatus.PLACED);

        OrderStateMachine.transition(order, OrderStatus.PAID);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);

        OrderStateMachine.transition(order, OrderStatus.FULFILLED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.FULFILLED);

        OrderStateMachine.transition(order, OrderStatus.REFUND_REQUESTED);
        OrderStateMachine.transition(order, OrderStatus.REFUNDED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.REFUNDED);
    }

    @Test
    void rejectsIllegalTransitions() {
        Order order = new Order();
        order.setStatus(OrderStatus.REFUNDED);

        assertThatThrownBy(() -> OrderStateMachine.transition(order, OrderStatus.PAID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Illegal order status transition");
    }
}
