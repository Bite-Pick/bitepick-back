package com.magambell.server.order.app.port.out;

import com.magambell.server.order.app.port.in.dto.CreateOrderDTO;
import com.magambell.server.order.domain.entity.Order;
import java.time.LocalDateTime;

public interface OrderCommandPort {
    /**
     * 대상 조건을 재검사하고 처리 상태를 독립 트랜잭션으로 확정한다. true인 경우에만 발송할 수 있다.
     * 벌크 갱신이므로 발송에 필요한 주문 엔티티는 이 메서드가 반환된 뒤 새로 조회한다.
     */
    boolean tryProcessReviewReminder(Long orderId, LocalDateTime startInclusive, LocalDateTime endExclusive);

    Order createOrder(CreateOrderDTO dto);
}
