package com.magambell.server.coupon.app.port.in.dto;

import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import com.magambell.server.coupon.domain.enums.RewardCouponOutcome;

/** 요청과 같은 순서의 지급 결과. 지급하지 못한 결과이면 coupon이 null이다. */
public record RewardCouponDTO(RewardCouponOutcome outcome, MemberCouponDTO coupon) {
}
