package com.magambell.server.coupon.app.port.out.response;

import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import java.time.LocalDateTime;

public record MemberCouponDTO(Long memberCouponId, String title, String description,
                               CouponDiscountType discountType, int discountValue, Integer maximumDiscountAmount,
                               int minimumOrderAmount, MemberCouponStatus status,
                               LocalDateTime issuedAt, LocalDateTime expiresAt) {

    public static MemberCouponDTO from(MemberCoupon coupon, LocalDateTime now) {
        var terms = coupon.getPolicyVersion().getTerms();
        return new MemberCouponDTO(coupon.getId(), terms.getTitle(), terms.getDescription(), terms.getDiscountType(),
                terms.getDiscountValue(), terms.getMaximumDiscountAmount(), terms.getMinimumOrderAmount(),
                coupon.effectiveStatusAt(now), coupon.getIssuedAt(), coupon.getExpiresAt());
    }
}
