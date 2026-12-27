package com.magambell.server.payment.app.port.in;

import com.magambell.server.order.domain.enums.RejectReason;
import com.magambell.server.payment.app.port.out.response.PaymentRefundDTO;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.infra.PortOnePaymentResponse;

public interface PaymentRefundUseCase {
    PaymentRefundDTO cancel(Payment payment, String reason, RejectReason rejectReason);

    PaymentRefundDTO confirmWebhook(Payment payment, PortOnePaymentResponse response);
}
