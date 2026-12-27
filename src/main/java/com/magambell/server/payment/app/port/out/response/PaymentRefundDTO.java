package com.magambell.server.payment.app.port.out.response;

import com.magambell.server.order.domain.enums.RejectReason;
import com.magambell.server.payment.domain.entity.PaymentRefund;
import com.magambell.server.payment.domain.enums.RefundStatus;

public record PaymentRefundDTO(String merchantUid, int requestedAmount, int refundedAmount, String reason,
                               RejectReason rejectReason, RefundStatus status) {
    public static PaymentRefundDTO from(PaymentRefund refund) {
        return new PaymentRefundDTO(refund.getMerchantUid(), refund.getRequestedAmount(), refund.getRefundedAmount(),
                refund.getReason(), refund.getRejectReason(), refund.getStatus());
    }
}
