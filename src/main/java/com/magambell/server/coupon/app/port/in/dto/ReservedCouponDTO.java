package com.magambell.server.coupon.app.port.in.dto;

import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.value.CouponDiscountResult;

/** 주문 생성 트랜잭션 내에서 관리 중인 쿠폰과 확정 금액을 전달하는 내부 결과이다. */
@SuppressWarnings({"EI_EXPOSE_REP2", "EI_EXPOSE_REP"})
public record ReservedCouponDTO(MemberCoupon memberCoupon, CouponDiscountResult amounts) {
}
