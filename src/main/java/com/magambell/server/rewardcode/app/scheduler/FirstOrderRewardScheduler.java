package com.magambell.server.rewardcode.app.scheduler;

import com.magambell.server.rewardcode.app.port.in.FirstOrderRewardUseCase;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 픽업 완료 직후 지급하지 못한 2차 보상을 다시 처리한다. */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "reward-code.first-order", name = "enabled", havingValue = "true", matchIfMissing = true)
public class FirstOrderRewardScheduler {

    private static final int BATCH_SIZE = 100;
    private final FirstOrderRewardUseCase firstOrderRewardUseCase;

    @Scheduled(cron = "${reward-code.first-order.cron:30 */5 * * * *}")
    public void processMissedRewards() {
        long processed = 0;
        long failed = 0;
        Long afterInviteeId = null;
        List<Long> inviteeIds;
        do {
            inviteeIds = firstOrderRewardUseCase.findUnprocessedInviteeIds(afterInviteeId, BATCH_SIZE);
            for (Long inviteeId : inviteeIds) {
                try {
                    firstOrderRewardUseCase.processFirstOrder(inviteeId);
                    processed++;
                } catch (RuntimeException e) {
                    failed++;
                    log.warn("첫 주문 추천 보상 재처리 실패 - 다음 실행에서 재시도: inviteeId={}", inviteeId, e);
                }
                // 실패한 건이 남아도 다음 회원으로 이동한다.
                afterInviteeId = inviteeId;
            }
        } while (inviteeIds.size() == BATCH_SIZE);
        if (processed + failed > 0) {
            log.info("첫 주문 추천 보상 재처리 완료: processed={}, failed={}", processed, failed);
        }
    }
}
