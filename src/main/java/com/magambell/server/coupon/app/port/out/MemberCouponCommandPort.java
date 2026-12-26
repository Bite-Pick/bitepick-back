package com.magambell.server.coupon.app.port.out;

import com.magambell.server.coupon.domain.entity.MemberCoupon;

public interface MemberCouponCommandPort {

    MemberCoupon save(MemberCoupon coupon);

    /** 조회로 관리 중인 쿠폰의 변경 사항과 새 상태 이력을 함께 반영한다. */
    void flushChanges();
}
