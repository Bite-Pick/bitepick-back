package com.magambell.server.notification.app.service;

import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.notification.app.port.in.ReviewReminderBatchUseCase;
import com.magambell.server.order.app.port.out.OrderQueryPort;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@RequiredArgsConstructor
@Service
public class ReviewReminderBatchService implements ReviewReminderBatchUseCase {

    private static final int BATCH_SIZE = 100;

    private final OrderQueryPort orderQueryPort;
    private final NotificationUseCase notificationUseCase;

    // 인스턴스 메모리에만 보관한다. 서버 재시작 후 첫 실행은 직전 1분부터 시작한다.
    private LocalDateTime lastAttemptedEndExclusive;

    // 배치 전체를 트랜잭션으로 묶지 않는다. 주문별 발송은 별도 빈의 트랜잭션을 통해 실행한다.
    @Override
    public synchronized void notifyReviewReminders(final LocalDateTime runAt) {
        LocalDateTime endExclusive = runAt.truncatedTo(ChronoUnit.MINUTES).minusHours(1);
        if (lastAttemptedEndExclusive != null && !endExclusive.isAfter(lastAttemptedEndExclusive)) {
            return;
        }
        LocalDateTime startInclusive = lastAttemptedEndExclusive == null
                ? endExclusive.minusMinutes(1) : lastAttemptedEndExclusive;
        // 성공 여부와 관계없이 이번에 시도할 구간을 먼저 기록해 조회·발송 실패를 재시도하지 않는다.
        lastAttemptedEndExclusive = endExclusive;
        Long afterOrderId = null;

        while (true) {
            List<Long> orderIds = orderQueryPort.findReviewReminderOrderIdsAfter(
                    startInclusive, endExclusive, afterOrderId, BATCH_SIZE);
            if (orderIds.isEmpty()) {
                return;
            }

            for (Long orderId : orderIds) {
                try {
                    notificationUseCase.notifyReviewReminder(orderId, startInclusive, endExclusive);
                } catch (RuntimeException e) {
                    log.error("리뷰 리마인드 주문 처리 실패 - orderId: {}", orderId, e);
                }
            }

            // 처리 실패로 NOT_PROCESSED가 남아도 같은 실행에서 다시 조회하지 않는다.
            afterOrderId = orderIds.get(orderIds.size() - 1);
            if (orderIds.size() < BATCH_SIZE) {
                return;
            }
        }
    }
}
