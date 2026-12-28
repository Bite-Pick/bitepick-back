package com.magambell.server.rewardcode.app.port.in;

public interface RewardRevocationUseCase {

    /**
     * 취소·환불된 주문을 근거로 지급한 2차 보상 쿠폰을 회수한다. 주문의 결제를 잠근 취소 트랜잭션에서 호출한다.
     * 이미 회수했거나 근거 보상이 없는 주문이면 아무 일도 하지 않는다.
     */
    void revokeForCanceledOrder(Long orderId);
}
