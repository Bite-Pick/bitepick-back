package com.magambell.server.coupon.app.port.out;

import com.magambell.server.coupon.domain.entity.MemberCoupon;
import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CouponOrderQueryPort {

    Page<MemberCoupon> findApplicableCoupons(Long userId, int orderAmount, LocalDateTime now, Pageable pageable);

    MemberCoupon findOwnedCoupon(Long userId, Long memberCouponId);
}
