package com.magambell.server.payment.app.service;

import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.order.domain.enums.RejectReason;
import com.magambell.server.payment.app.port.in.PaymentRefundUseCase;
import com.magambell.server.payment.app.port.out.PaymentRefundJournalPort;
import com.magambell.server.payment.app.port.out.PortOnePort;
import com.magambell.server.payment.app.port.out.response.PaymentRefundDTO;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.domain.enums.PaymentStatus;
import com.magambell.server.payment.domain.enums.RefundStatus;
import com.magambell.server.payment.infra.PortOnePaymentResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class PaymentRefundService implements PaymentRefundUseCase {
    private final PaymentRefundJournalPort refundJournal;
    private final PortOnePort portOnePort;

    @Override
    public PaymentRefundDTO cancel(Payment payment, String reason, RejectReason rejectReason) {
        var refund = refundJournal.begin(payment.getMerchantUid(), payment.getAmount(), reason, rejectReason);
        // 결제 없이 종료(환불액 0원)한 뒤 늦게 결제됐을 수 있으므로, 실제 환불이 확인된 기록만 재조회를 생략한다.
        if (refund.status() == RefundStatus.CONFIRMED && refund.refundedAmount() > 0) {
            return refund;
        }
        try {
            if (payment.getTransactionId() != null && payment.getTransactionId().startsWith("test_")) {
                return refundJournal.confirm(payment.getMerchantUid(),
                        payment.isPaid() || payment.getPaidAt() != null ? payment.getAmount() : 0);
            }
            boolean neverPaid = !payment.isPaid() && payment.getPaidAt() == null;
            PortOnePaymentResponse response;
            try {
                response = portOnePort.getPaymentById(payment.getMerchantUid());
            } catch (NotFoundException e) {
                if (!neverPaid) {
                    throw e;
                }
                return refundJournal.confirm(payment.getMerchantUid(), 0);
            }
            validateIdentityAndAmount(payment, response);
            // 결제사에서도 결제되지 않았음을 확인했다. 이후 결제가 성공하면 지연 결제로 환불한다.
            if (neverPaid && (response.status() == PaymentStatus.READY || response.status() == PaymentStatus.FAILED)) {
                return refundJournal.confirm(payment.getMerchantUid(), 0);
            }
            refundJournal.reopenForLatePayment(payment.getMerchantUid());
            if (response.status() == PaymentStatus.PAID) {
                // 취소 요청의 응답만으로 확정하지 않는다. 비동기 취소·응답 유실을 재조회로 구분한다.
                portOnePort.cancelPayment(payment.getMerchantUid(), payment.getAmount(), refund.reason());
                response = portOnePort.getPaymentById(payment.getMerchantUid());
            }
            validateFullCancellation(payment, response);
            return refundJournal.confirm(payment.getMerchantUid(), payment.getAmount());
        } catch (RuntimeException e) {
            refundJournal.markUnknown(payment.getMerchantUid(), e.getClass().getSimpleName());
            throw e;
        }
    }

    @Override
    public PaymentRefundDTO confirmWebhook(Payment payment, PortOnePaymentResponse response) {
        refundJournal.begin(payment.getMerchantUid(), payment.getAmount(), "외부 결제 취소", null);
        try {
            validateFullCancellation(payment, response);
            return refundJournal.confirm(payment.getMerchantUid(), payment.getAmount());
        } catch (RuntimeException e) {
            refundJournal.markUnknown(payment.getMerchantUid(), e.getClass().getSimpleName());
            throw e;
        }
    }

    private void validateIdentityAndAmount(Payment payment, PortOnePaymentResponse response) {
        if (response == null || !payment.getMerchantUid().equals(response.id()) || response.amount() == null
                || response.amount().total() != payment.getAmount()) {
            throw new InvalidRequestException(ErrorCode.TOTAL_PRICE_NOT_EQUALS);
        }
    }

    private void validateFullCancellation(Payment payment, PortOnePaymentResponse response) {
        validateIdentityAndAmount(payment, response);
        if (response.status() != PaymentStatus.CANCELLED || response.amount().cancelled() == null
                || response.amount().cancelled().intValue() != payment.getAmount()) {
            throw new InvalidRequestException(ErrorCode.REFUND_NOT_CONFIRMED);
        }
    }
}
