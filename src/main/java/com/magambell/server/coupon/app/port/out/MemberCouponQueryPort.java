package com.magambell.server.coupon.app.port.out;

import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface MemberCouponQueryPort {

    Optional<MemberCoupon> findByIssueRequest(Long userId, CouponIssueSource source, String requestKey);

    boolean existsByUserAndPolicy(Long userId, Long policyId);

    Page<MemberCouponDTO> getMemberCoupons(Long userId, MemberCouponStatus status, LocalDateTime now, Pageable pageable);

    List<MemberCoupon> findExpiredAvailableForUpdate(LocalDateTime now, int limit);
}
