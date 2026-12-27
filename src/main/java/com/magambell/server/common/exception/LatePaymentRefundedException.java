package com.magambell.server.common.exception;

import com.magambell.server.common.enums.ErrorCode;

/** 종료된 주문의 늦은 결제를 환불했음을 고객에게 알린다. 환불 결과는 롤백하지 않아야 한다. */
public class LatePaymentRefundedException extends InvalidRequestException {

    public LatePaymentRefundedException() {
        super(ErrorCode.LATE_PAYMENT_REFUNDED);
    }
}
