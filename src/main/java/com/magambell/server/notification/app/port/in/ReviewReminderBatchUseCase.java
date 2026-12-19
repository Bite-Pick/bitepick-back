package com.magambell.server.notification.app.port.in;

import java.time.LocalDateTime;

public interface ReviewReminderBatchUseCase {
    /**
     * UTC 실행 시각을 기준으로 완료 후 1시간에 도달한 주문을 이전 시도 구간 끝부터 이어서 처리한다.
     * 구간은 메모리에만 보관하며, 재시작 후 첫 실행은 직전 1분만 처리한다.
     */
    void notifyReviewReminders(LocalDateTime runAt);
}
