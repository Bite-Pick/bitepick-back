package com.magambell.server.order.app.service;

import static com.magambell.server.payment.domain.enums.PaymentStatus.READY;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.common.exception.UnauthorizedException;
import com.magambell.server.coupon.app.port.in.CouponReservationUseCase;
import com.magambell.server.coupon.domain.value.CouponOrderAmount;
import com.magambell.server.goods.app.port.out.GoodsQueryPort;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.order.app.port.in.OrderUseCase;
import com.magambell.server.order.app.port.in.OrderCancellationUseCase;
import com.magambell.server.order.app.port.in.request.CreateOrderServiceRequest;
import com.magambell.server.order.app.port.in.request.CustomerOrderListServiceRequest;
import com.magambell.server.order.app.port.in.request.OwnerOrderListServiceRequest;
import com.magambell.server.order.app.port.in.request.RejectOrderServiceRequest;
import com.magambell.server.order.app.port.out.OrderCommandPort;
import com.magambell.server.order.app.port.out.OrderQueryPort;
import com.magambell.server.order.app.port.out.response.CreateOrderResponseDTO;
import java.time.LocalTime;
import com.magambell.server.order.app.port.out.response.OrderDetailDTO;
import com.magambell.server.order.app.port.out.response.OrderListDTO;
import com.magambell.server.order.app.port.out.response.OrderStoreSalesSummaryDTO;
import com.magambell.server.order.app.port.out.response.OrderStoreListDTO;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.payment.app.port.in.dto.CreatePaymentDTO;
import com.magambell.server.payment.app.port.out.PaymentCommandPort;
import com.magambell.server.payment.app.port.out.PaymentQueryPort;
import com.magambell.server.payment.app.port.out.PaymentRefundJournalPort;
import com.magambell.server.payment.app.port.out.response.StoreSalesSummaryDTO;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.store.app.port.out.StoreQueryPort;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.entity.User;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Service
public class OrderService implements OrderUseCase {

    private static final List<OrderStatus> OWNER_LIST_VALID_STATUSES = List.of(
            OrderStatus.PENDING,
            OrderStatus.PAID,
            OrderStatus.ACCEPTED,
            OrderStatus.COMPLETED,
            OrderStatus.CANCELED
    );

    private final OrderCommandPort orderCommandPort;
    private final OrderQueryPort orderQueryPort;
    private final GoodsQueryPort goodsQueryPort;
    private final UserQueryPort userQueryPort;
    private final PaymentCommandPort paymentCommandPort;
    private final PaymentQueryPort paymentQueryPort;
    private final PaymentRefundJournalPort paymentRefundJournalPort;
    private final StoreQueryPort storeQueryPort;
    private final NotificationUseCase notificationUseCase;
    private final CouponReservationUseCase couponReservationUseCase;
    private final OrderCancellationUseCase orderCancellationUseCase;

    @Transactional
    @Override
    public CreateOrderResponseDTO createOrder(final CreateOrderServiceRequest request, final Long userId,
                                              final LocalDateTime now) {
        if (request == null || now == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_ORDER_REQUEST);
        }
        User user = userQueryPort.findById(userId);
        Goods goods = goodsQueryPort.findById(request.goodsId());

        int totalPrice = validateOrderRequest(request, goods, now);

        Order order = orderCommandPort.createOrder(request.toDTO(user, goods, totalPrice));
        if (request.memberCouponId() != null) {
            var reservedCoupon = couponReservationUseCase.reserveCoupon(request.memberCouponId(), order);
            order.applyReservedCoupon(reservedCoupon.memberCoupon(), reservedCoupon.amounts());
        }

        Payment payment = paymentCommandPort.createReadyPayment(
                new CreatePaymentDTO(order,
                        order.getPaymentAmount(),
                        READY)
        );

        return new CreateOrderResponseDTO(payment.getMerchantUid(), payment.getAmount());
    }

    @Override
    public List<OrderListDTO> getOrderList(final CustomerOrderListServiceRequest request, final Long userId) {
        User user = userQueryPort.findById(userId);
        return orderQueryPort.getOrderList(PageRequest.of(request.page() - 1, request.size()), user.getId());
    }

    @Override
    public OrderDetailDTO getOrderDetail(final Long orderId, final Long userId) {
        User user = userQueryPort.findById(userId);
        return orderQueryPort.getOrderDetail(orderId, user.getId());
    }

    @Override
    public List<OrderStoreListDTO> getOrderStoreList(final OwnerOrderListServiceRequest request, final Long userId) {
        if (request.orderStatus() != null && !OWNER_LIST_VALID_STATUSES.contains(request.orderStatus())) {
            throw new InvalidRequestException(ErrorCode.INVALID_ORDER_STATUS);
        }
        User user = userQueryPort.findById(userId);
        return orderQueryPort.getOrderStoreList(PageRequest.of(request.page() - 1, request.size()), user.getId()
                , request.orderStatus());
    }

    @Override
    public OrderStoreSalesSummaryDTO getStoreSalesSummary(final Long userId, final LocalDateTime calculatedAt) {
        User user = userQueryPort.findById(userId);
        Store store = storeQueryPort.getStoreByUser(user)
                .orElseThrow(() -> new NotFoundException(ErrorCode.STORE_NOT_FOUND));
        LocalDate monthStartDate = calculatedAt.toLocalDate().withDayOfMonth(1);
        StoreSalesSummaryDTO summary = paymentQueryPort.getStoreSalesSummary(
                store.getId(), monthStartDate.atStartOfDay(), calculatedAt);

        return new OrderStoreSalesSummaryDTO(
                summary.totalAmount(),
                summary.totalOrderCount(),
                summary.monthlyAmount(),
                summary.monthlyOrderCount(),
                monthStartDate,
                summary.firstSoldAt(),
                calculatedAt
        );
    }

    @Transactional
    @Override
    public void approveOrder(final Long orderId, final Long userId, final LocalDateTime now) {
        User user = userQueryPort.findById(userId);
        Order found = orderQueryPort.findOwnerWithAllById(orderId);
        Order order = paymentQueryPort.findByMerchantUidWithLockAndRelations(found.getPayment().getMerchantUid()).getOrder();
        validateApproveOrder(user, order, now);
        if (paymentRefundJournalPort.find(order.getPayment().getMerchantUid()).isPresent()) {
            throw new InvalidRequestException(ErrorCode.ORDER_CANCELLATION_PENDING);
        }
        order.accepted();

        notificationUseCase.notifyApproveOrder(order.getUser(), order.getPickupTime());
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @Override
    public void rejectOrder(final RejectOrderServiceRequest request) {
        orderCancellationUseCase.rejectByOwner(request);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @Override
    public void cancelOrder(final Long orderId, final Long userId) {
        orderCancellationUseCase.cancelByCustomer(orderId, userId);
    }

    @Transactional
    @Override
    public void completedOrder(final Long orderId, final Long userId) {
        User user = userQueryPort.findById(userId);
        Order order = orderQueryPort.findOwnerWithAllById(orderId);

        validateCompletedOrder(user, order);
        order.completed(LocalDateTime.now(ZoneOffset.UTC));
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @Override
    public void batchRejectOrdersBeforePickup(final LocalDateTime pickupTime, final LocalDateTime createdAtCutOff) {
        rejectSystemOrders(orderQueryPort.findByPaidBeforePickupRejectProcessedOrders(pickupTime, createdAtCutOff));
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @Override
    public void autoRejectOrdersAfter(final LocalDateTime minusMinutes, final LocalDateTime pickupTime) {
        rejectSystemOrders(orderQueryPort.findByAutoRejectProcessedOrders(minusMinutes, pickupTime));
    }

    private void rejectSystemOrders(List<Order> orders) {
        for (Order order : orders) {
            try {
                // 주문마다 별도 트랜잭션: 한 건의 환불 실패가 다른 주문까지 롤백하지 않는다.
                orderCancellationUseCase.rejectBySystem(order.getId());
            } catch (RuntimeException e) {
                log.error("시스템 주문 취소 미확정 - 재확인 필요: orderId={}", order.getId(), e);
            }
        }
    }

    private int validateOrderRequest(final CreateOrderServiceRequest request, final Goods goods,
                                      final LocalDateTime now) {
        int totalPrice = CouponOrderAmount.from(goods.getSalePrice(), request.quantity()).value();
        if (request.totalPrice() != totalPrice) {
            throw new InvalidRequestException(ErrorCode.INVALID_TOTAL_PRICE);
        }

        // 픽업 시간의 시간 부분만 추출하여 상품의 판매 시간대와 비교
        LocalTime pickupLocalTime = request.pickupTime().toLocalTime();
        LocalTime goodsStartTime = goods.getStartTime().toLocalTime();
        LocalTime goodsEndTime = goods.getEndTime().toLocalTime();
        
        // 자정을 넘는 시간대 처리 (예: 23:00 ~ 02:00)
        boolean isValidTime;
        if (goodsEndTime.isBefore(goodsStartTime)) {
            // 자정을 넘는 경우: 시작 시간 이후이거나 종료 시간 이전이면 유효
            isValidTime = !pickupLocalTime.isBefore(goodsStartTime) || !pickupLocalTime.isAfter(goodsEndTime);
        } else {
            // 일반적인 경우: 시작과 종료 사이에 있어야 함
            isValidTime = !pickupLocalTime.isBefore(goodsStartTime) && !pickupLocalTime.isAfter(goodsEndTime);
        }
        
        if (!isValidTime) {
            throw new InvalidRequestException(ErrorCode.INVALID_PICKUP_TIME);
        }

        if (!request.pickupTime().isAfter(now)) {
            throw new InvalidRequestException(ErrorCode.INVALID_NOW_TIME_PICKUP_TIME);
        }
        return totalPrice;
    }

    private void validateApproveOrder(final User user, final Order order, final LocalDateTime now) {
        if (!order.isOwner(user)) {
            throw new UnauthorizedException(ErrorCode.ORDER_NO_ACCESS);
        }

        validateOrderForDecision(order);

        if (order.getPickupTime().isBefore(now)) {
            throw new InvalidRequestException(ErrorCode.INVALID_PICKUP_TIME);
        }
    }

    private void validateCompletedOrder(final User user, final Order order) {
        if (!order.isOwner(user)) {
            throw new UnauthorizedException(ErrorCode.ORDER_NO_ACCESS);
        }

        if (order.getOrderStatus() != OrderStatus.ACCEPTED) {
            throw new InvalidRequestException(ErrorCode.ORDER_NOT_APPROVED);
        }
    }

    private void validateOrderForDecision(final Order order) {
        log.info("주문 상태 검증 - orderId: {}, currentStatus: {}", order.getId(), order.getOrderStatus());
        
        if (order.getOrderStatus() == OrderStatus.ACCEPTED) {
            log.warn("이미 승인된 주문 - orderId: {}", order.getId());
            throw new InvalidRequestException(ErrorCode.ORDER_ALREADY_ACCEPTED);
        }

        if (order.getOrderStatus() == OrderStatus.REJECTED) {
            log.warn("이미 거절된 주문 - orderId: {}", order.getId());
            throw new InvalidRequestException(ErrorCode.ORDER_ALREADY_REJECTED);
        }

        if (order.getOrderStatus() != OrderStatus.PAID) {
            log.error("결제 완료되지 않은 주문 - orderId: {}, status: {}", order.getId(), order.getOrderStatus());
            throw new InvalidRequestException(ErrorCode.INVALID_PAYMENT_STATUS_PAID);
        }
    }

}
