package com.magambell.server.coupon.app.port.in.dto;

import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import com.magambell.server.coupon.domain.value.CouponDiscountResult;

public record AvailableCouponDTO(MemberCouponDTO coupon, CouponDiscountResult amounts) {
}
