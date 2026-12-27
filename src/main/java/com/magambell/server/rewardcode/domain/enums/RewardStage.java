package com.magambell.server.rewardcode.domain.enums;

public enum RewardStage {
    /** 코드 등록과 동시에 지급한다. */
    REGISTRATION,
    /** 추천받은 친구의 첫 주문이 픽업 완료되면 지급한다. */
    FIRST_ORDER
}
