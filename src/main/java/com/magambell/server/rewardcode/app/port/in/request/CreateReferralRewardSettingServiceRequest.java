package com.magambell.server.rewardcode.app.port.in.request;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** 정책 ID가 null인 단계·대상에는 보상을 지급하지 않는다. */
public record CreateReferralRewardSettingServiceRequest(boolean enabled, Long registrationInviterPolicyId,
                                                        Long registrationFriendPolicyId,
                                                        Long firstOrderInviterPolicyId,
                                                        Long firstOrderFriendPolicyId) {

    public List<Long> policyIds() {
        return Stream.of(registrationInviterPolicyId, registrationFriendPolicyId, firstOrderInviterPolicyId,
                firstOrderFriendPolicyId).filter(Objects::nonNull).distinct().toList();
    }
}
