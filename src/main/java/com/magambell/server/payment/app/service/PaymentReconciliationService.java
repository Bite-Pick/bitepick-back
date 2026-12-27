package com.magambell.server.payment.app.service;

import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.app.port.in.CouponPaymentUseCase;
import com.magambell.server.order.app.port.in.OrderCancellationUseCase;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.order.domain.enums.RejectReason;
import com.magambell.server.payment.app.port.in.PaymentReconciliationUseCase;
import com.magambell.server.payment.app.port.in.PaymentResultUseCase;
import com.magambell.server.payment.app.port.out.PaymentQueryPort;
import com.magambell.server.payment.app.port.out.PaymentRefundJournalPort;
import com.magambell.server.payment.app.port.out.PortOnePort;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.domain.enums.PaymentStatus;
import com.magambell.server.payment.infra.PortOnePaymentResponse;
import com.magambell.server.stock.app.port.in.StockUseCase;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.goods.domain.enums.SaleStatus;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.REQUIRES_NEW)
public class PaymentReconciliationService implements PaymentReconciliationUseCase {
    private final PaymentQueryPort paymentQueryPort;
    private final PaymentRefundJournalPort refundJournal;
    private final PortOnePort portOnePort;
    private final PaymentResultUseCase paymentResultUseCase;
    private final CouponPaymentUseCase couponPaymentUseCase;
    private final OrderCancellationUseCase orderCancellationUseCase;
    private final StockUseCase stockUseCase;
    private final Clock clock;

    public PaymentReconciliationService(PaymentQueryPort paymentQueryPort, PaymentRefundJournalPort refundJournal,
                                         PortOnePort portOnePort, PaymentResultUseCase paymentResultUseCase,
                                         CouponPaymentUseCase couponPaymentUseCase,
                                         OrderCancellationUseCase orderCancellationUseCase, StockUseCase stockUseCase,
                                         @Qualifier("couponClock") Clock clock) {
        this.paymentQueryPort = paymentQueryPort;
        this.refundJournal = refundJournal;
        this.portOnePort = portOnePort;
        this.paymentResultUseCase = paymentResultUseCase;
        this.couponPaymentUseCase = couponPaymentUseCase;
        this.orderCancellationUseCase = orderCancellationUseCase;
        this.stockUseCase = stockUseCase;
        this.clock = clock;
    }

    @Override
    public void reconcile(String merchantUid, LocalDateTime pendingBefore) {
        if (merchantUid == null || pendingBefore == null) {
            throw new IllegalArgumentException("결제 재확인 요청이 올바르지 않습니다.");
        }
        Payment payment = paymentQueryPort.findByMerchantUidWithLockAndRelations(merchantUid);
        var refund = refundJournal.find(merchantUid);
        if (refund.isPresent()) {
            // 환불이 확인된 기록은 외부 재취소 없이 내부 변경만 재시도한다. 결제 없이 취소한 기록은 늦은 결제를 다시 확인한다.
            orderCancellationUseCase.reconcileCancellation(merchantUid, refund.get().rejectReason());
            return;
        }
        if (payment.getPaymentStatus() == PaymentStatus.READY && payment.getCreatedAt().isAfter(pendingBefore)) {
            return;
        }
        PortOnePaymentResponse response;
        try {
            response = portOnePort.getPaymentById(merchantUid);
        } catch (NotFoundException e) {
            reconcileNeverAttempted(payment, e);
            return;
        }
        validateResponse(payment, response);
        switch (response.status()) {
            case PAID -> reconcilePaid(payment, response);
            case FAILED -> {
                if (payment.getPaymentStatus() == PaymentStatus.READY) {
                    paymentResultUseCase.applyVerifiedResult(payment, response);
                } else if (payment.getPaymentStatus() == PaymentStatus.FAILED) {
                    couponPaymentUseCase.releaseFailedPayment(payment.getOrder());
                }
            }
            case CANCELLED -> orderCancellationUseCase.reconcileCancellation(merchantUid, null);
            // 대기 시간이 지났고 결제사에서도 미결제임을 확인했다. 이후 결제되면 지연 결제로 환불한다.
            case READY -> {
                if (payment.getPaymentStatus() == PaymentStatus.READY) {
                    paymentResultUseCase.closeUnpaid(payment);
                }
            }
        }
        // 조회 실패와 결제 승인 대기·가상계좌 등 미지원 상태는 예외로 끝나므로 예약을 유지하고 다시 확인한다.
    }

    /** 결제사에 결제 이력이 없으면 결제창을 열지 않은 주문이다. */
    private void reconcileNeverAttempted(Payment payment, NotFoundException e) {
        switch (payment.getPaymentStatus()) {
            case READY -> paymentResultUseCase.closeUnpaid(payment);
            case FAILED -> couponPaymentUseCase.releaseFailedPayment(payment.getOrder());
            default -> throw e;
        }
    }

    private void reconcilePaid(Payment payment, PortOnePaymentResponse response) {
        if (payment.isPaid()) {
            // 이미 반영한 결제는 재고·알림을 반복하지 않고 남은 쿠폰 예약만 확정한다.
            couponPaymentUseCase.confirmPayment(payment.getOrder());
            return;
        }
        Order order = payment.getOrder();
        var now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        if (payment.getPaymentStatus() == PaymentStatus.READY && canProceed(order, now)
                && couponPaymentUseCase.canConfirmPayment(order) && stockUseCase.canFulfill(order)) {
            paymentResultUseCase.applyVerifiedResult(payment, response);
        } else {
            // 픽업 경과·재고 부족·다른 주문에 재사용된 쿠폰 등은 기존 주문을 되살리지 않는다.
            orderCancellationUseCase.reconcileCancellation(payment.getMerchantUid(), RejectReason.SYSTEM);
        }
    }

    private boolean canProceed(Order order, LocalDateTime now) {
        if (order.getOrderStatus() != OrderStatus.PENDING || !order.getPickupTime().isAfter(now)
                || order.getUser().getUserRole() != UserRole.CUSTOMER
                || order.getUser().getUserStatus() != UserStatus.ACTIVE || order.getOrderGoodsList().isEmpty()) {
            return false;
        }
        return order.getOrderGoodsList().stream().allMatch(item -> {
            var goods = item.getGoods();
            var store = goods.getStore();
            return goods.getSaleStatus() == SaleStatus.ON && store.getApproved() == Approved.APPROVED
                    && store.getUser().getUserStatus() == UserStatus.ACTIVE
                    && goods.isPickupTimeAvailable(order.getPickupTime());
        });
    }

    private void validateResponse(Payment payment, PortOnePaymentResponse response) {
        if (response == null || response.status() == null || !payment.getMerchantUid().equals(response.id())
                || response.amount() == null || !payment.getAmount().equals(response.amount().total())) {
            throw new InvalidRequestException(ErrorCode.TOTAL_PRICE_NOT_EQUALS);
        }
    }
}
