package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import java.util.List;

public interface RewardGrantQueryPort {

    List<RewardGrant> findAwaitingFirstOrder(Long inviteeId);

    /** 해당 주문을 첫 완료 주문으로 삼아 처리한 2차 보상. */
    List<RewardGrant> findBySourceOrder(Long orderId);

    /** 이력을 잠그고 최신 상태로 갱신한다. 교착 상태를 막기 위해 ID 순으로 잠근다. */
    void lockAndRefresh(List<RewardGrant> grants);

    List<Long> findInviteeIdsWithCompletedOrder(Long afterInviteeId, int limit);
}
