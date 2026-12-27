package com.magambell.server.rewardcode.domain.value;

import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.enums.RewardStage;

/** 쿠폰 발급 요청의 고정 식별값. 같은 지급을 재시도하면 항상 같은 값을 만들어 쿠폰이 중복 발급되지 않게 한다. */
public final class RewardIssueKey {

    private RewardIssueKey() {
    }

    /** 친구는 평생 한 번만 추천받으므로 친구의 회원 ID가 추천 건을 식별한다. */
    public static String referral(RewardStage stage, RewardRecipientRole role, Long inviteeId) {
        return stage.name() + ":" + role.name() + ":" + inviteeId;
    }

    /** 발급 요청은 회원별로 구분되므로 코드 ID만으로 한 회원의 등록 건을 식별한다. */
    public static String promotion(Long rewardCodeId) {
        return "CODE:" + rewardCodeId;
    }
}
