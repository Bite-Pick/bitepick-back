package com.magambell.server.order.domain.enums;

import com.magambell.server.payment.domain.enums.RefundStatus;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 고객에게 보여 주는 환불 상태. 응답 유실 등 내부 재확인 상태는 처리 중으로 표현한다. */
@Getter
@RequiredArgsConstructor
public enum OrderRefundStatus {
    PENDING("환불 처리 중"),
    COMPLETED("환불 완료");

    private final String text;

    /** 환불 기록이 없거나 결제 없이 종료돼 환불할 금액이 없었으면 null을 반환한다. */
    public static OrderRefundStatus of(final RefundStatus status, final Integer refundedAmount) {
        if (status == null) {
            return null;
        }
        if (status != RefundStatus.CONFIRMED) {
            return PENDING;
        }
        return refundedAmount != null && refundedAmount > 0 ? COMPLETED : null;
    }
}
