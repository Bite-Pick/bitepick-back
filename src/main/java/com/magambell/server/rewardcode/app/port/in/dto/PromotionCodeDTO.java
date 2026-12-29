package com.magambell.server.rewardcode.app.port.in.dto;

import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import java.time.LocalDateTime;

/** 연결된 쿠폰 정책은 현재 최신 버전이다. createdAt은 서버 기본 시간대로 기록된 값이다. */
public record PromotionCodeDTO(Long rewardCodeId, String code, boolean active, CouponPolicyDTO couponPolicy,
                               LocalDateTime registrationStartsAt, LocalDateTime registrationEndsAt,
                               Integer issuanceLimit, int issuedCount, LocalDateTime createdAt) {

    public static PromotionCodeDTO of(RewardCode code, CouponPolicyDTO policy) {
        return new PromotionCodeDTO(code.getId(), code.getCode(), code.isActive(), policy,
                code.getRegistrationStartsAt(), code.getRegistrationEndsAt(), code.getIssuanceLimit(),
                code.getIssuedCount(), code.getCreatedAt());
    }

    /** 한도가 없으면 null을 반환한다. */
    public Integer remainingCount() {
        return issuanceLimit == null ? null : issuanceLimit - issuedCount;
    }
}
