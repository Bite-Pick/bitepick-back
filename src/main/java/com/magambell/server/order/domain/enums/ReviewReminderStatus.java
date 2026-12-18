package com.magambell.server.order.domain.enums;

public enum ReviewReminderStatus {
    NOT_PROCESSED,
    // 발송 권한 확보 완료. 토큰 없음과 발송 실패도 재시도하지 않는다.
    PROCESSED
}
