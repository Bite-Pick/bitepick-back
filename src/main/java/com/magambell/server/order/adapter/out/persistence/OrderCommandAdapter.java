package com.magambell.server.order.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.order.app.port.in.dto.CreateOrderDTO;
import com.magambell.server.order.app.port.out.OrderCommandPort;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.repository.OrderRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Adapter
public class OrderCommandAdapter implements OrderCommandPort {

    private final OrderRepository orderRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Override
    public boolean tryProcessReviewReminder(final Long orderId, final LocalDateTime startInclusive,
                                            final LocalDateTime endExclusive) {
        // 발송 전에 커밋한다. 이후 발송 실패나 호출자 롤백으로 재발송하지 않는다.
        return orderRepository.processReviewReminderIfEligible(orderId, startInclusive, endExclusive) == 1;
    }

    @Override
    public Order createOrder(final CreateOrderDTO dto) {
        return orderRepository.save(dto.toOrder());
    }
}
