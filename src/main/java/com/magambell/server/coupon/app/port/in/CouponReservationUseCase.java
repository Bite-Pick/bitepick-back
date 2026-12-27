package com.magambell.server.coupon.app.port.in;

import com.magambell.server.coupon.app.port.in.dto.ReservedCouponDTO;
import com.magambell.server.order.domain.entity.Order;

public interface CouponReservationUseCase {

    /** 주문 생성 트랜잭션 내부에서만 호출한다. */
    ReservedCouponDTO reserveCoupon(Long memberCouponId, Order order);
}
