package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.RewardCode;

public interface RewardCodeCommandPort {

    RewardCode save(RewardCode rewardCode);

    /** 바이트픽 코드를 저장한다. 개인 추천코드를 포함해 같은 문자열의 코드가 있으면 DuplicateException이 발생한다. */
    RewardCode savePromotion(RewardCode rewardCode);

    /** 발급 수량을 하나 늘린다. 전체 한도에 도달했으면 늘리지 않고 false를 반환한다. */
    boolean tryIncreaseIssuedCount(Long rewardCodeId);
}
