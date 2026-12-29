package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.utility.KoreanTimeUtility;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.rewardcode.app.port.in.dto.ReferralRewardSettingDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

public record ReferralRewardSettingResponse(
        int versionNumber,
        boolean enabled,
        Rewards registrationReward,
        Rewards firstOrderReward,
        @Schema(description = "이 버전을 등록한 시각. 한국 시간 +09:00")
        OffsetDateTime createdAt
) {
    @Schema(description = "null인 대상에게는 지급하지 않는다.")
    public record Rewards(LinkedCouponPolicyResponse inviterPolicy, LinkedCouponPolicyResponse friendPolicy) {

        private static Rewards of(CouponPolicyDTO inviterPolicy, CouponPolicyDTO friendPolicy) {
            return new Rewards(LinkedCouponPolicyResponse.from(inviterPolicy), LinkedCouponPolicyResponse.from(friendPolicy));
        }
    }

    public static ReferralRewardSettingResponse from(ReferralRewardSettingDTO dto) {
        return new ReferralRewardSettingResponse(dto.versionNumber(), dto.enabled(),
                Rewards.of(dto.registrationInviterPolicy(), dto.registrationFriendPolicy()),
                Rewards.of(dto.firstOrderInviterPolicy(), dto.firstOrderFriendPolicy()),
                KoreanTimeUtility.fromServerTime(dto.createdAt()));
    }
}
