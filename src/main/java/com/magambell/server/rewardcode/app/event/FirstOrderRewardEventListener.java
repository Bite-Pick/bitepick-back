package com.magambell.server.rewardcode.app.event;

import com.magambell.server.order.app.event.OrderCompletedEvent;
import com.magambell.server.rewardcode.app.port.in.FirstOrderRewardUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class FirstOrderRewardEventListener {

    private final FirstOrderRewardUseCase firstOrderRewardUseCase;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handle(OrderCompletedEvent event) {
        try {
            firstOrderRewardUseCase.processFirstOrder(event.customerId());
        } catch (RuntimeException e) {
            log.warn("첫 주문 추천 보상 지급 실패 - 배치에서 재시도: orderId={}", event.orderId(), e);
        }
    }
}
