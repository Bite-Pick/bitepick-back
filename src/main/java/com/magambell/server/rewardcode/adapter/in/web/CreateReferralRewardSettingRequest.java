package com.magambell.server.rewardcode.adapter.in.web;

import com.magambell.server.rewardcode.app.port.in.request.CreateReferralRewardSettingServiceRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateReferralRewardSettingRequest(
        @Schema(description = "true면 신규 추천 등록 허용, false면 중단. 허용하려면 쿠폰 정책을 하나 이상 연결해야 한다.")
        @NotNull(message = "친구 추천 운영 여부를 선택해 주세요.")
        Boolean enabled,
        @Schema(description = "1차 보상: 추천코드로 가입하면 지급. 생략하면 지급하지 않음")
        @Valid Rewards registrationReward,
        @Schema(description = "2차 보상: 친구의 첫 주문 픽업 완료 시 지급. 생략하면 지급하지 않음")
        @Valid Rewards firstOrderReward
) {
    public record Rewards(
            @Schema(description = "추천인에게 지급할 쿠폰 정책 ID. null이면 지급하지 않음")
            @Positive(message = "쿠폰 정책 ID가 올바르지 않습니다.")
            Long inviterPolicyId,
            @Schema(description = "추천받은 친구에게 지급할 쿠폰 정책 ID. null이면 지급하지 않음")
            @Positive(message = "쿠폰 정책 ID가 올바르지 않습니다.")
            Long friendPolicyId
    ) {
    }

    public CreateReferralRewardSettingServiceRequest toService() {
        Rewards none = new Rewards(null, null);
        Rewards first = registrationReward == null ? none : registrationReward;
        Rewards second = firstOrderReward == null ? none : firstOrderReward;
        return new CreateReferralRewardSettingServiceRequest(enabled, first.inviterPolicyId(), first.friendPolicyId(),
                second.inviterPolicyId(), second.friendPolicyId());
    }
}
