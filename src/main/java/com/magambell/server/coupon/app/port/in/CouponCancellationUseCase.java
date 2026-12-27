package com.magambell.server.coupon.app.port.in;

import com.magambell.server.order.domain.entity.Order;

public interface CouponCancellationUseCase {
    /** 결제 취소·실패 또는 전체 환불을 확인한 호출자 트랜잭션에서만 실행한다. */
    void restoreAfterCancellation(Order order);
}
