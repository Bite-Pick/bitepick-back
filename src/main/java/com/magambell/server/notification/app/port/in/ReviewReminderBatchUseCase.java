package com.magambell.server.notification.app.port.in;

import java.time.LocalDateTime;

public interface ReviewReminderBatchUseCase {
    /** UTC 실행 시각을 기준으로 직전 1분 동안 완료 후 1시간에 도달한 주문을 처리한다. */
    void notifyReviewReminders(LocalDateTime runAt);
}
