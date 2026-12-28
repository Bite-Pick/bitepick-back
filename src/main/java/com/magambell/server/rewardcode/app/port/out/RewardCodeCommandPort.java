package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.RewardCode;

public interface RewardCodeCommandPort {

    RewardCode save(RewardCode rewardCode);

    /** 발급 수량을 하나 늘린다. 전체 한도에 도달했으면 늘리지 않고 false를 반환한다. */
    boolean tryIncreaseIssuedCount(Long rewardCodeId);
}
