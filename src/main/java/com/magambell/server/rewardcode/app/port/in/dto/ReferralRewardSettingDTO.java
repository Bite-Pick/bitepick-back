package com.magambell.server.rewardcode.app.port.in.dto;

import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import java.time.LocalDateTime;
import java.util.Map;

/** 연결된 쿠폰 정책은 현재 최신 버전이며, 지급 대상이 아니면 null이다. createdAt은 서버 기본 시간대로 기록된 값이다. */
public record ReferralRewardSettingDTO(int versionNumber, boolean enabled, CouponPolicyDTO registrationInviterPolicy,
                                       CouponPolicyDTO registrationFriendPolicy,
                                       CouponPolicyDTO firstOrderInviterPolicy, CouponPolicyDTO firstOrderFriendPolicy,
                                       LocalDateTime createdAt) {

    public static ReferralRewardSettingDTO of(ReferralRewardSetting setting, Map<Long, CouponPolicyDTO> policies) {
        return new ReferralRewardSettingDTO(setting.getVersionNumber(), setting.isEnabled(),
                find(setting, policies, RewardStage.REGISTRATION, RewardRecipientRole.INVITER),
                find(setting, policies, RewardStage.REGISTRATION, RewardRecipientRole.REGISTRANT),
                find(setting, policies, RewardStage.FIRST_ORDER, RewardRecipientRole.INVITER),
                find(setting, policies, RewardStage.FIRST_ORDER, RewardRecipientRole.REGISTRANT),
                setting.getCreatedAt());
    }

    private static CouponPolicyDTO find(ReferralRewardSetting setting, Map<Long, CouponPolicyDTO> policies,
                                        RewardStage stage, RewardRecipientRole role) {
        Long policyId = setting.policyIdFor(stage, role);
        return policyId == null ? null : policies.get(policyId);
    }
}
