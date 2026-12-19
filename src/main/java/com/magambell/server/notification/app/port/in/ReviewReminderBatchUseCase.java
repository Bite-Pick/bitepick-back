package com.magambell.server.notification.app.port.in;

import java.time.LocalDateTime;

public interface ReviewReminderBatchUseCase {
    /**
     * UTC 실행 시각을 기준으로 완료 후 1시간에 도달한 주문을 전체 페이지 조회가 완료된 구간 끝부터 처리한다.
     * 조회 실패 시 시작점을 유지해 다음 실행에서 재조회하며, 이미 처리한 주문은 재발송하지 않는다.
     * 구간은 메모리에만 보관하며, 재시작 후 첫 실행은 직전 1분만 처리한다.
     */
    void notifyReviewReminders(LocalDateTime runAt);
}
