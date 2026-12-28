package com.magambell.server.rewardcode.app.port.in;

import java.util.List;

public interface FirstOrderRewardUseCase {

    /** 친구의 첫 완료 주문을 근거로 지급 대기 중인 2차 보상을 처리한다. 처리할 보상이나 완료 주문이 없으면 아무 일도 하지 않는다. */
    void processFirstOrder(Long inviteeId);

    /** 주문을 완료했지만 2차 보상이 아직 처리되지 않은 친구를 회원 ID 순으로 조회한다. afterInviteeId가 null이면 처음부터 조회한다. */
    List<Long> findUnprocessedInviteeIds(Long afterInviteeId, int limit);
}
