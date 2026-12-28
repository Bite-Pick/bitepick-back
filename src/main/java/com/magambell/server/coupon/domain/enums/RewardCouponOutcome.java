package com.magambell.server.coupon.domain.enums;

public enum RewardCouponOutcome {
    ISSUED,
    /** 같은 지급 요청으로 이미 발급한 쿠폰이 있어 기존 결과를 반환했다. */
    ALREADY_ISSUED,
    RECIPIENT_UNAVAILABLE,
    COUPON_EXPIRED
}
