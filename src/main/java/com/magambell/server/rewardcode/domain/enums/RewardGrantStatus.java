package com.magambell.server.rewardcode.domain.enums;

public enum RewardGrantStatus {
    PENDING,
    ISSUED,
    /** 지급 조건을 더 이상 충족할 수 없어 지급하지 않고 종료했다. */
    CANCELED,
    /** 지급 근거 주문이 환불되어 회수했다. */
    REVOKED
}
