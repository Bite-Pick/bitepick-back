package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import java.util.Optional;

public interface RewardCodeQueryPort {

    Optional<RewardCode> findPersonalCode(Long ownerId);

    RewardCode findByCode(RewardCodeText code);

    /** 바이트픽 코드를 잠그고 최신 상태로 읽는다. 개인 추천코드의 ID이면 찾을 수 없는 것으로 처리한다. */
    RewardCode findPromotionForUpdate(Long rewardCodeId);

    /** 이미 읽은 코드를 잠그고 최신 상태로 갱신한다. */
    void lockAndRefresh(RewardCode rewardCode);

    boolean exists(RewardCodeText code);
}
