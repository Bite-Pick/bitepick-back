package com.magambell.server.coupon.domain.repository;

import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface MemberCouponRepositoryCustom {

    Page<MemberCoupon> getMemberCoupons(Long userId, MemberCouponStatus status, LocalDateTime now, Pageable pageable);

    List<MemberCoupon> findExpiredAvailableForUpdate(LocalDateTime now, int limit);

    Page<MemberCoupon> getApplicableCoupons(Long userId, int orderAmount, LocalDateTime now, Pageable pageable);

    Optional<MemberCoupon> findOwnedCouponWithPolicy(Long userId, Long memberCouponId);
}
