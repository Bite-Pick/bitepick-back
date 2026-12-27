package com.magambell.server.coupon.app.port.in;

import com.magambell.server.order.domain.entity.Order;

public interface CouponPaymentUseCase {
    void confirmPayment(Order order);

    void releaseFailedPayment(Order order);
}
