package com.magambell.server.order.app.port.out;

import com.magambell.server.order.app.port.out.response.CompletedOrderDTO;
import com.magambell.server.order.app.port.out.response.OrderDetailDTO;
import com.magambell.server.order.app.port.out.response.OrderListDTO;
import com.magambell.server.order.app.port.out.response.OrderStoreListDTO;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.entity.OrderGoods;
import com.magambell.server.order.domain.enums.OrderStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

public interface OrderQueryPort {
    /** UTC 완료 시각 구간 [startInclusive, endExclusive)의 대상 ID를 완료 시각, ID 순으로 조회한다. */
    List<Long> findReviewReminderOrderIds(LocalDateTime startInclusive, LocalDateTime endExclusive, int limit);

    /** 배치용 ID 오름차순 조회. afterOrderId가 null이면 첫 묶음이며, 이후에는 해당 ID를 제외한다. */
    List<Long> findReviewReminderOrderIdsAfter(LocalDateTime startInclusive, LocalDateTime endExclusive,
                                              Long afterOrderId, int limit);

    Order findById(Long orderId);

    /** 완료 시각이 가장 빠른 주문. 완료한 뒤 취소·환불된 주문도 포함한다. */
    Optional<CompletedOrderDTO> findFirstCompletedOrder(Long customerId);

    List<OrderListDTO> getOrderList(Pageable pageable, Long userId);

    OrderDetailDTO getOrderDetail(Long orderId, Long userId);

    List<OrderStoreListDTO> getOrderStoreList(Pageable pageable, Long userId, OrderStatus orderStatus);

    Order findOwnerWithAllById(Long orderId);

    Order findWithAllById(Long orderId);

    OrderGoods findOrderGoodsById(Long orderGoodsId);

    List<Order> findOrdersToNotifyByPickupTime(LocalDateTime pickupTime);

    List<Order> findByPaidBeforePickupRejectProcessedOrders(LocalDateTime pickupTime, LocalDateTime createdAtCutOff);

    List<Order> findByAutoRejectProcessedOrders(LocalDateTime minusMinutes, LocalDateTime pickupTime);
}
