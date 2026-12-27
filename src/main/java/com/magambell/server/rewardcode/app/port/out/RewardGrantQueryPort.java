package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import java.util.List;

public interface RewardGrantQueryPort {

    List<RewardGrant> findAwaitingFirstOrder(Long inviteeId);

    /** 이력을 잠그고 최신 상태로 갱신한다. 교착 상태를 막기 위해 ID 순으로 잠근다. */
    void lockAndRefresh(List<RewardGrant> grants);

    List<Long> findInviteeIdsWithCompletedOrder(Long afterInviteeId, int limit);
}
