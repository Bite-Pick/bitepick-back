package com.magambell.server.coupon.app.port.out;

import com.magambell.server.coupon.domain.entity.MemberCoupon;

public interface CouponReservationQueryPort {

    MemberCoupon findOwnedCouponForUpdate(Long userId, Long memberCouponId);
}
