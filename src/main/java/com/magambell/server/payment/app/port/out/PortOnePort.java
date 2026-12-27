package com.magambell.server.payment.app.port.out;

import com.magambell.server.payment.infra.PortOnePaymentResponse;

public interface PortOnePort {
    /** 결제를 시도한 이력이 없으면 NotFoundException, 결과를 알 수 없는 오류는 다른 예외를 던진다. */
    PortOnePaymentResponse getPaymentById(String paymentId);

    void cancelPayment(String paymentId, Integer totalPrice, String reason);
}
