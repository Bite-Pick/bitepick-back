package com.magambell.server.order.app.event;

/** 픽업 완료가 커밋된 뒤 처리할 후속 작업용 이벤트. */
public record OrderCompletedEvent(Long orderId, Long customerId) {
}
