package com.magambell.server.coupon.domain.enums;

public enum MemberCouponStatus {
    AVAILABLE,
    RESERVED,
    USED,
    EXPIRED,
    /** 지급 근거가 취소돼 회수한 쿠폰. 다시 사용할 수 없다. */
    REVOKED
}
