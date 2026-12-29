package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.utility.KoreanTimeUtility;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.rewardcode.app.port.out.response.PromotionCodeRegistrationDTO;
import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

public record PromotionCodeRegistrationResponse(
        String registrationId,
        String userId,
        String name,
        @Schema(description = "닉네임이 없는 회원이면 null")
        String nickName,
        String email,
        @Schema(description = "한국 시간 +09:00")
        OffsetDateTime registeredAt,
        @Schema(description = "지급 처리 결과. 거절된 등록 요청은 이력에 남지 않는다.")
        RewardGrantStatus grantStatus,
        String memberCouponId,
        String couponTitle,
        @Schema(description = "지급한 쿠폰의 현재 상태")
        MemberCouponStatus couponStatus
) {
    public static PromotionCodeRegistrationResponse from(PromotionCodeRegistrationDTO dto) {
        return new PromotionCodeRegistrationResponse(dto.registrationId().toString(), dto.userId().toString(), dto.name(),
                dto.nickName(), dto.email(), KoreanTimeUtility.fromUtc(dto.registeredAt()), dto.grantStatus(),
                dto.memberCouponId().toString(), dto.couponTitle(), dto.couponStatus());
    }
}
