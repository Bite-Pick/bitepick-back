package com.magambell.server.order.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.UnauthorizedException;
import com.magambell.server.coupon.app.port.in.CouponCancellationUseCase;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.order.app.port.in.OrderCancellationUseCase;
import com.magambell.server.order.app.port.in.request.RejectOrderServiceRequest;
import com.magambell.server.order.app.port.out.OrderQueryPort;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.order.domain.enums.RejectReason;
import com.magambell.server.payment.app.port.in.PaymentRefundUseCase;
import com.magambell.server.payment.app.port.out.PaymentQueryPort;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.domain.enums.PaymentCompletionType;
import com.magambell.server.payment.domain.enums.PaymentStatus;
import com.magambell.server.rewardcode.app.port.in.RewardRevocationUseCase;
import com.magambell.server.stock.app.port.in.StockUseCase;
import com.magambell.server.user.app.port.out.UserQueryPort;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class OrderCancellationService implements OrderCancellationUseCase {
    private final OrderQueryPort orderQueryPort;
    private final UserQueryPort userQueryPort;
    private final PaymentQueryPort paymentQueryPort;
    private final PaymentRefundUseCase paymentRefundUseCase;
    private final CouponCancellationUseCase couponCancellationUseCase;
    private final RewardRevocationUseCase rewardRevocationUseCase;
    private final StockUseCase stockUseCase;
    private final NotificationUseCase notificationUseCase;

    @Override
    public void reconcileCancellation(String merchantUid, RejectReason rejectReason) {
        var payment = paymentQueryPort.findByMerchantUidWithLockAndRelations(merchantUid);
        cancelConfirmed(payment.getOrder(), "결제 재확인 후 주문 취소", rejectReason);
    }

    @Override
    public void cancelByCustomer(Long orderId, Long userId) {
        var user = userQueryPort.findById(userId);
        var order = lockPayment(orderQueryPort.findWithAllById(orderId)).getOrder();
        if (!Objects.equals(order.getUser().getId(), user.getId())) {
            throw new UnauthorizedException(ErrorCode.ORDER_NO_ACCESS);
        }
        if (order.getOrderStatus() == OrderStatus.CANCELED
                && order.getPayment().getPaymentStatus() == PaymentStatus.CANCELLED) {
            return;
        }
        if (order.getOrderStatus() != OrderStatus.PENDING) {
            validatePaidOrder(order);
        }
        cancelConfirmed(order, "고객님 주문 취소", null);
    }

    @Override
    public void rejectByOwner(RejectOrderServiceRequest request) {
        var user = userQueryPort.findById(request.userId());
        var order = lockPayment(orderQueryPort.findOwnerWithAllById(request.orderId())).getOrder();
        if (!order.isOwner(user)) {
            throw new UnauthorizedException(ErrorCode.ORDER_NO_ACCESS);
        }
        if (request.rejectReason() == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_REJECT_REASON);
        }
        if (order.getOrderStatus() == OrderStatus.REJECTED
                && order.getPayment().getPaymentStatus() == PaymentStatus.CANCELLED) {
            return;
        }
        validatePaidOrder(order);
        cancelConfirmed(order, "사장님 주문 취소", request.rejectReason());
    }

    @Override
    public void rejectBySystem(Long orderId) {
        // 결제 이후 고객이 탈퇴하거나 매장 승인이 해제돼도 환불해야 하므로 회원·매장 상태로 거르지 않는다.
        var order = lockPayment(orderQueryPort.findById(orderId)).getOrder();
        // 스케줄러가 조회한 이후 다른 요청에서 승인·취소·거절됐을 수 있다.
        if (order.getOrderStatus() != OrderStatus.PAID) {
            return;
        }
        cancelConfirmed(order, "시스템 주문 취소", RejectReason.SYSTEM);
    }

    private Payment lockPayment(Order order) {
        if (order.getPayment() == null) {
            throw new InvalidRequestException(ErrorCode.PAYMENT_NOT_FOUND);
        }
        return paymentQueryPort.findByMerchantUidWithLockAndRelations(order.getPayment().getMerchantUid());
    }

    private void cancelConfirmed(Order order, String reason, RejectReason rejectReason) {
        Payment payment = order.getPayment();
        var confirmation = paymentRefundUseCase.cancel(payment, reason, rejectReason);
        couponCancellationUseCase.restoreAfterCancellation(order);
        rewardRevocationUseCase.revokeForCanceledOrder(order.getId());
        if (payment.getPaymentStatus() == PaymentStatus.CANCELLED) {
            return;
        }
        // isPaid()일 때만 복구하는 기존 재고 로직이므로 결제 상태 변경 전에 실행한다.
        stockUseCase.restoreStockIfNecessary(payment);
        if (confirmation.rejectReason() == null) {
            order.cancelled(PaymentCompletionType.REDIRECT);
        } else {
            order.rejected(confirmation.rejectReason());
            notificationUseCase.notifyRejectOrder(order.getUser());
        }
    }

    private void validatePaidOrder(Order order) {
        if (order.getOrderStatus() == OrderStatus.ACCEPTED) {
            throw new InvalidRequestException(ErrorCode.ORDER_ALREADY_ACCEPTED);
        }
        if (order.getOrderStatus() == OrderStatus.REJECTED) {
            throw new InvalidRequestException(ErrorCode.ORDER_ALREADY_REJECTED);
        }
        if (order.getOrderStatus() != OrderStatus.PAID) {
            throw new InvalidRequestException(ErrorCode.INVALID_PAYMENT_STATUS_PAID);
        }
    }
}
