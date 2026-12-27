package com.magambell.server.coupon.app.port.in.dto;

import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import java.time.LocalDateTime;

public record IssuedCouponDTO(Long memberCouponId, Long policyId, Long policyVersionId,
                               LocalDateTime issuedAt, LocalDateTime expiresAt, MemberCouponStatus status) {

    public static IssuedCouponDTO from(MemberCoupon coupon) {
        return new IssuedCouponDTO(coupon.getId(), coupon.getPolicy().getId(), coupon.getPolicyVersion().getId(),
                coupon.getIssuedAt(), coupon.getExpiresAt(), coupon.getStatus());
    }
}
