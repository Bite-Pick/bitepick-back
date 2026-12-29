package com.magambell.server.supporters.app.port.out.response;

/** 보상이 지급된 추천 건수. 추천인과 친구가 모두 쿠폰을 받아도 단계마다 한 번만 센다. */
public record RewardCountDTO(long first, long second) {

    public static final RewardCountDTO NONE = new RewardCountDTO(0, 0);
}
