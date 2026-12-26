package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.coupon.app.port.out.CouponOrderQueryPort;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.repository.MemberCouponRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Adapter
@RequiredArgsConstructor
public class CouponOrderQueryAdapter implements CouponOrderQueryPort {

    private final MemberCouponRepository memberCouponRepository;

    @Override
    public Page<MemberCoupon> findApplicableCoupons(Long userId, int orderAmount, LocalDateTime now, Pageable pageable) {
        return memberCouponRepository.getApplicableCoupons(userId, orderAmount, now, pageable);
    }

    @Override
    public MemberCoupon findOwnedCoupon(Long userId, Long memberCouponId) {
        // 타인의 쿠폰도 존재하지 않는 쿠폰과 같은 오류로 처리한다.
        return memberCouponRepository.findOwnedCouponWithPolicy(userId, memberCouponId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.MEMBER_COUPON_NOT_FOUND));
    }
}
