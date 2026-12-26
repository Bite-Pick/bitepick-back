package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.coupon.app.port.out.MemberCouponQueryPort;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.repository.MemberCouponRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@Adapter
@RequiredArgsConstructor
public class MemberCouponQueryAdapter implements MemberCouponQueryPort {

    private final MemberCouponRepository memberCouponRepository;

    @Override
    public Optional<MemberCoupon> findByIssueRequest(Long userId, CouponIssueSource source, String requestKey) {
        return memberCouponRepository.findByUserIdAndIssueSourceAndIssueRequestKey(userId, source, requestKey);
    }

    @Override
    public boolean existsByUserAndPolicy(Long userId, Long policyId) {
        return memberCouponRepository.findFirstByUserIdAndPolicyId(userId, policyId).isPresent();
    }
}
