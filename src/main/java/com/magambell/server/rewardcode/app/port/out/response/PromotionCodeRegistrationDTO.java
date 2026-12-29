package com.magambell.server.rewardcode.app.port.out.response;

import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import java.time.LocalDateTime;

/** 시각은 UTC이다. 저장된 쿠폰 상태는 만료 배치 전까지 AVAILABLE이므로 withCouponStatusAt으로 현재 상태를 구한다. */
public record PromotionCodeRegistrationDTO(Long registrationId, Long userId, String name, String nickName, String email,
                                           LocalDateTime registeredAt, RewardGrantStatus grantStatus,
                                           Long memberCouponId, String couponTitle, MemberCouponStatus couponStatus,
                                           LocalDateTime couponExpiresAt) {

    public PromotionCodeRegistrationDTO withCouponStatusAt(LocalDateTime now) {
        boolean expired = couponStatus == MemberCouponStatus.AVAILABLE && !now.isBefore(couponExpiresAt);
        return expired ? new PromotionCodeRegistrationDTO(registrationId, userId, name, nickName, email, registeredAt,
                grantStatus, memberCouponId, couponTitle, MemberCouponStatus.EXPIRED, couponExpiresAt) : this;
    }
}
