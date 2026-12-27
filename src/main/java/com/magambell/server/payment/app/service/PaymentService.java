package com.magambell.server.payment.app.service;

import static com.magambell.server.payment.domain.enums.PaymentStatus.CANCELLED;
import static com.magambell.server.payment.domain.enums.PaymentStatus.FAILED;
import static com.magambell.server.payment.domain.enums.PaymentStatus.PAID;
import static com.magambell.server.payment.domain.enums.PaymentStatus.READY;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.app.port.in.CouponPaymentUseCase;
import com.magambell.server.coupon.app.port.in.CouponCancellationUseCase;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.payment.app.port.in.PaymentUseCase;
import com.magambell.server.payment.app.port.in.PaymentResultUseCase;
import com.magambell.server.payment.app.port.in.PaymentRefundUseCase;
import com.magambell.server.payment.app.port.in.request.PaymentRedirectPaidServiceRequest;
import com.magambell.server.payment.app.port.in.request.PortOneWebhookServiceRequest;
import com.magambell.server.payment.app.port.out.PaymentQueryPort;
import com.magambell.server.payment.app.port.out.PortOnePort;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.domain.enums.PaymentCompletionType;
import com.magambell.server.payment.infra.PortOnePaymentResponse;
import com.magambell.server.stock.app.port.in.StockUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Transactional(readOnly = true)
@Service
public class PaymentService implements PaymentUseCase, PaymentResultUseCase {
    public static final String MERCHANT_UID_PREFIX = "ORDER_";

    private final PortOnePort portOnePort;
    private final PaymentQueryPort paymentQueryPort;
    private final StockUseCase stockUseCase;
    private final NotificationUseCase notificationUseCase;
    private final CouponPaymentUseCase couponPaymentUseCase;
    private final CouponCancellationUseCase couponCancellationUseCase;
    private final PaymentRefundUseCase paymentRefundUseCase;

    @Transactional
    @Override
    public void redirectPaid(final PaymentRedirectPaidServiceRequest request) {
        var response = portOnePort.getPaymentById(request.paymentId());
        var payment = paymentQueryPort.findByMerchantUidWithLockAndRelations(response.id());
        completePaid(payment, response, PaymentCompletionType.REDIRECT);
    }

    @Transactional
    @Override
    public void webhook(final PortOneWebhookServiceRequest request) {
        var response = portOnePort.getPaymentById(request.paymentId());
        var payment = paymentQueryPort.findByMerchantUidWithLockAndRelations(response.id());
        switch (request.paymentStatus()) {
            case PAID -> completePaid(payment, response, PaymentCompletionType.WEBHOOK);
            case CANCELLED -> completeCancelled(payment, response);
            case FAILED -> completeFailed(payment, response);
            default -> { }
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    @Override
    public void applyVerifiedResult(Payment payment, PortOnePaymentResponse response) {
        if (response == null || !payment.getMerchantUid().equals(response.id()) || response.amount() == null
                || !payment.getAmount().equals(response.amount().total())) {
            throw new InvalidRequestException(ErrorCode.TOTAL_PRICE_NOT_EQUALS);
        }
        // 백그라운드 재조회도 결제사 검증 결과를 반영하는 WEBHOOK 처리 경로를 공유한다.
        switch (response.status()) {
            case PAID -> completePaid(payment, response, PaymentCompletionType.WEBHOOK);
            case FAILED -> completeFailed(payment, response);
            case CANCELLED -> completeCancelled(payment, response);
            default -> { }
        }
    }

    private void completePaid(Payment payment, PortOnePaymentResponse response, PaymentCompletionType source) {
        if (source == PaymentCompletionType.REDIRECT && payment.getPaymentCompletionType() == PaymentCompletionType.WEBHOOK
                || source == PaymentCompletionType.WEBHOOK && payment.getPaymentCompletionType() == PaymentCompletionType.REDIRECT
                || payment.isPaid()) {
            return;
        }
        validatePaid(response, payment);
        couponPaymentUseCase.confirmPayment(payment.getOrder());
        stockUseCase.decreaseForPayment(payment);
        payment.paid(response, source);
        notificationUseCase.notifyPaidOrder(payment.getOrderStoreOwner());
    }

    private void completeCancelled(Payment payment, PortOnePaymentResponse response) {
        if (payment.getPaymentStatus() == CANCELLED) {
            return;
        }
        var confirmation = paymentRefundUseCase.confirmWebhook(payment, response);
        couponCancellationUseCase.restoreAfterCancellation(payment.getOrder());
        stockUseCase.restoreStockIfNecessary(payment);
        if (confirmation.rejectReason() != null) {
            payment.getOrder().rejected(confirmation.rejectReason());
            payment.cancel(PaymentCompletionType.WEBHOOK);
            notificationUseCase.notifyRejectOrder(payment.getOrder().getUser());
        } else {
            payment.hookCancel();
        }
    }

    private void completeFailed(Payment payment, PortOnePaymentResponse response) {
        if (payment.getPaymentStatus() == FAILED) {
            return;
        }
        if (payment.getPaymentStatus() != READY) {
            throw new InvalidRequestException(ErrorCode.PAYMENT_ALREADY_PROCESSED);
        }
        if (response.status() != FAILED) {
            throw new InvalidRequestException(ErrorCode.INVALID_PAYMENT_STATUS_FAILED);
        }
        couponPaymentUseCase.releaseFailedPayment(payment.getOrder());
        payment.failed();
        stockUseCase.restoreStockIfNecessary(payment);
    }

    private void validatePaid(PortOnePaymentResponse response, Payment payment) {
        if (response.status() != PAID) {
            throw new InvalidRequestException(ErrorCode.INVALID_PAYMENT_STATUS_PAID);
        }
        if (response.amount() == null || !payment.getAmount().equals(response.amount().total())) {
            throw new InvalidRequestException(ErrorCode.TOTAL_PRICE_NOT_EQUALS);
        }
        if (payment.getPaymentStatus() != READY || payment.getOrder().getOrderStatus() != OrderStatus.PENDING) {
            throw new InvalidRequestException(ErrorCode.PAYMENT_ALREADY_PROCESSED);
        }
    }
}
