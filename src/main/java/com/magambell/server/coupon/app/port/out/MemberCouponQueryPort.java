package com.magambell.server.coupon.app.port.out;

import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import java.util.Optional;

public interface MemberCouponQueryPort {

    Optional<MemberCoupon> findByIssueRequest(Long userId, CouponIssueSource source, String requestKey);

    boolean existsByUserAndPolicy(Long userId, Long policyId);
}
