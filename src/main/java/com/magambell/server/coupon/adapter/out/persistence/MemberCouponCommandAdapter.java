package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.coupon.app.port.out.MemberCouponCommandPort;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.repository.MemberCouponRepository;
import lombok.RequiredArgsConstructor;

@Adapter
@RequiredArgsConstructor
public class MemberCouponCommandAdapter implements MemberCouponCommandPort {

    private final MemberCouponRepository memberCouponRepository;

    @Override
    public MemberCoupon save(MemberCoupon coupon) {
        return memberCouponRepository.saveAndFlush(coupon);
    }

    @Override
    public void flushChanges() {
        // 불변 이력을 merge하지 않고, 관리 중인 쿠폰의 dirty checking 및 PERSIST 전파를 사용한다.
        memberCouponRepository.flush();
    }
}
