package com.magambell.server.payment.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.order.domain.enums.RejectReason;
import com.magambell.server.payment.domain.enums.RefundStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 외부 환불 결과는 주문 트랜잭션과 독립적으로 보존한다. 잠긴 결제와의 FK 잠금 경합을 피한다. */
@Getter
@Entity
@Table(name = "payment_refund", indexes = @Index(name = "idx_payment_refund_status", columnList = "status"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentRefund extends BaseTimeEntity {
    @Id
    @Column(length = 100)
    private String merchantUid;

    @Column(nullable = false)
    private int requestedAmount;

    @Column(nullable = false)
    private int refundedAmount;

    @Column(nullable = false, length = 100)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private RejectReason rejectReason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RefundStatus status;

    @Column(length = 100)
    private String failureType;

    private LocalDateTime confirmedAt;

    public static PaymentRefund request(String merchantUid, int amount, String reason, RejectReason rejectReason) {
        if (merchantUid == null || merchantUid.isBlank() || amount <= 0 || reason == null || reason.isBlank()) {
            throw new InvalidRequestException(ErrorCode.INVALID_REFUND_REQUEST);
        }
        PaymentRefund refund = new PaymentRefund();
        refund.merchantUid = merchantUid;
        refund.requestedAmount = amount;
        refund.reason = reason;
        refund.rejectReason = rejectReason;
        refund.status = RefundStatus.REQUESTED;
        return refund;
    }

    public void validateAmount(int amount) {
        if (requestedAmount != amount) {
            throw new InvalidRequestException(ErrorCode.TOTAL_PRICE_NOT_EQUALS);
        }
    }

    public void confirm(int refundedAmount) {
        if (refundedAmount != 0 && refundedAmount != requestedAmount) {
            throw new InvalidRequestException(ErrorCode.INVALID_REFUND_REQUEST);
        }
        if (status == RefundStatus.CONFIRMED) {
            if (this.refundedAmount != refundedAmount) {
                throw new InvalidRequestException(ErrorCode.INVALID_REFUND_REQUEST);
            }
            return;
        }
        this.refundedAmount = refundedAmount;
        status = RefundStatus.CONFIRMED;
        failureType = null;
        confirmedAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    /** 결제 없이 종료한 뒤 늦게 결제된 경우, 실제 환불을 진행할 수 있도록 기록을 다시 연다. */
    public void reopenForLatePayment() {
        if (status == RefundStatus.CONFIRMED && refundedAmount == 0) {
            status = RefundStatus.REQUESTED;
            confirmedAt = null;
        }
    }

    public void markUnknown(String failureType) {
        if (status != RefundStatus.CONFIRMED) {
            status = RefundStatus.UNKNOWN;
            this.failureType = failureType.substring(0, Math.min(failureType.length(), 100));
        }
    }
}
